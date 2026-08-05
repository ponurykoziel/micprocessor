package com.example.micprocessor.vc.server;

import com.example.micprocessor.vc.protocol.VcFrame;
import com.example.micprocessor.vc.transport.VcServerConnectionHandler;
import com.example.micprocessor.vc.transport.VcServerTransport;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import org.jboss.logging.Logger;

import io.quarkus.runtime.ShutdownEvent;

import jakarta.enterprise.event.Observes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Voice chat server orchestrator — manages rooms, sessions, and the tick scheduler.
 * <p>
 * CDI {@code @ApplicationScoped} bean. Active only when {@code micprocessor.vc.enabled=true}.
 * Implements {@link VcServerConnectionHandler} so the WebSocket endpoint can hand off
 * new connections.
 * </p>
 * <p>
 * Startup: gated by {@code micprocessor.vc.enabled}. The server starts as late as
 * possible — the tick scheduler is started in the constructor (which is only created
 * when the bean is instantiated, which only happens when VC is enabled).
 * </p>
 */
@ApplicationScoped
public class VcServer implements VcServerConnectionHandler {

    private static final Logger LOG = Logger.getLogger(VcServer.class);

    /** Heartbeat timeout in milliseconds (30 seconds). */
    private static final long HEARTBEAT_TIMEOUT_MS = 30_000;

    @Inject
    VcServerConfig config;

    @ConfigProperty(name = "micprocessor.vc.enabled", defaultValue = "false")
    boolean vcEnabled;

    private final Map<String, VcRoom> rooms = new ConcurrentHashMap<>();
    private final Map<String, VcClientSession> sessions = new ConcurrentHashMap<>();
    private final AtomicInteger clientIdCounter = new AtomicInteger(0);

    /** In-memory event log for the VC server status page. */
    private final List<Event> events = new CopyOnWriteArrayList<>();
    private static final int MAX_EVENTS = 200;

    private ScheduledExecutorService tickExecutor;
    private volatile boolean running = false;

    // ── Lifecycle ──────────────────────────────────────────────────

    /**
     * Stop the server on shutdown.
     *
     * @param event shutdown event
     */
    void onStop(@Observes ShutdownEvent event) {
        stop();
    }

    // ── Manual start/stop ──────────────────────────────────────────

    /**
     * Start the VC server manually. No-op if already running or disabled.
     */
    public synchronized void start() {
        if (!vcEnabled) {
            LOG.info("VC server disabled — cannot start");
            return;
        }
        if (running) {
            LOG.info("VC server already running");
            return;
        }

        int tickMs = config.getTickIntervalMs();
        int frameSamples = config.getFrameSamples();

        LOG.infof("VC server starting (maxClients=%d, maxClientsPerRoom=%d, protocolVersion=%d, tickInterval=%dms, frameSize=%d)",
                config.getMaxClients(), config.getMaxClientsPerRoom(), config.getProtocolVersion(),
                tickMs, frameSamples);

        tickExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "vc-tick-scheduler");
            t.setDaemon(true);
            return t;
        });

        tickExecutor.scheduleAtFixedRate(this::tick, tickMs, tickMs, TimeUnit.MILLISECONDS);

        running = true;

        // Create default room so clients have somewhere to go
        if (!rooms.containsKey("general")) {
            VcRoom general = new VcRoom("general", "General", frameSamples);
            rooms.put("general", general);
            event("room", "created", "Default room 'General' (general) created");
            LOG.info("VC: default room 'General' created");
        }

        event("server", "started", "VC server started — tick scheduler running at " + tickMs + "ms interval");
        LOG.infof("VC server started — tick scheduler running at %dms interval", tickMs);
    }

    /**
     * Stop the VC server. No-op if not running.
     */
    public synchronized void stop() {
        if (tickExecutor == null) return;
        LOG.info("VC server stopping...");
        running = false;
        tickExecutor.shutdownNow();
        // Close all sessions
        for (VcClientSession session : sessions.values()) {
            session.leaveRoom();
            session.getTransport().close();
        }
        sessions.clear();
        rooms.clear();
        tickExecutor = null;
        event("server", "stopped", "VC server stopped");
        LOG.info("VC server stopped");
    }

    // ── Tick scheduler ─────────────────────────────────────────────

    /**
     * One tick of the server: mix and broadcast for all rooms, then check heartbeats.
     */
    private void tick() {
        try {
            // Mix and broadcast for all rooms
            for (VcRoom room : rooms.values()) {
                room.mixAndBroadcast();
            }

            // Heartbeat monitoring — check for timed-out sessions
            long now = System.currentTimeMillis();
            for (VcClientSession session : sessions.values()) {
                if (session.isTimedOut(HEARTBEAT_TIMEOUT_MS)) {
                    LOG.warnf("VC: heartbeat timeout for %s (%s) — removing",
                            session.getNickname(), session.getClientId());
                    cleanupSession(session);
                }
            }
        } catch (Exception e) {
            LOG.errorf(e, "VC tick error");
        }
    }

    // ── Connection handling ────────────────────────────────────────

    @Override
    public void onConnect(VcServerTransport transport) {
        if (!vcEnabled || !running) {
            LOG.debug("VC connection received but VC is not running — closing");
            transport.close();
            return;
        }

        if (sessions.size() >= config.getMaxClients()) {
            LOG.warn("VC server full — rejecting connection");
            event("connection", "rejected", "Connection rejected — server full");
            transport.send(VcFrame.encodeError(VcFrame.ERR_SERVER_FULL,
                    "{\"message\":\"Server is full\"}"));
            transport.close();
            return;
        }

        // Generate a temporary session ID — the real clientId is assigned after handshake
        String tempId = "tmp-" + transport.getRemoteAddress();
        LOG.infof("VC: new connection from %s", transport.getRemoteAddress());
        event("connection", "opened", "New connection from " + transport.getRemoteAddress());

        // Set up message handler to process frames
        transport.onMessage(data -> handleIncomingFrame(transport, data));
    }

    @Override
    public void onDisconnect(VcServerTransport transport) {
        // Find and clean up the session associated with this transport
        VcClientSession session = findSessionByTransport(transport);
        if (session != null) {
            LOG.infof("VC: %s disconnected", session.getNickname());
            event("connection", "closed", session.getNickname() + " (" + session.getClientId() + ") disconnected");
            cleanupSession(session);
        }
    }

    // ── Frame handling ─────────────────────────────────────────────

    /**
     * Handle an incoming frame from a client.
     *
     * @param transport the transport the frame arrived on
     * @param data      raw frame bytes
     */
    private void handleIncomingFrame(VcServerTransport transport, byte[] data) {
        if (data.length == 0) return;

        byte type = VcFrame.getType(data);
        try {
            switch (type) {
                case VcFrame.TYPE_HANDSHAKE -> handleHandshake(transport, data);
                case VcFrame.TYPE_AUDIO -> handleAudio(transport, data);
                case VcFrame.TYPE_CONTROL -> handleControl(transport, data);
                default -> LOG.warnf("VC: unknown frame type 0x%02X from %s", type, transport.getRemoteAddress());
            }
        } catch (Exception e) {
            LOG.errorf(e, "VC: error handling frame type 0x%02X", type);
        }
    }

    /**
     * Handle a HANDSHAKE frame — validate protocol version, assign clientId, send ACK.
     */
    private void handleHandshake(VcServerTransport transport, byte[] data) {
        VcFrame.HandshakeData hs = VcFrame.decodeHandshake(data);

        if (hs.protocolVersion() != config.getProtocolVersion()) {
            LOG.warnf("VC: protocol mismatch — client has %d, server has %d",
                    hs.protocolVersion(), config.getProtocolVersion());
            transport.send(VcFrame.encodeError(VcFrame.ERR_PROTOCOL_MISMATCH,
                    String.format("{\"message\":\"Protocol version mismatch: server expects %d\"}",
                            config.getProtocolVersion())));
            transport.close();
            return;
        }

        int frameSamples = config.getFrameSamples();
        String clientId = String.format("%08x", clientIdCounter.incrementAndGet());
        VcClientSession session = new VcClientSession(clientId, hs.nickname(), transport,
                frameSamples, config.getPlayoutCapacity(), config.getPlayoutPredelayFrames());
        sessions.put(clientId, session);

        LOG.infof("VC: handshake OK — clientId=%s, nickname=%s, frameSize=%d", clientId, hs.nickname(), frameSamples);
        event("handshake", "ok", hs.nickname() + " handshaked — clientId=" + clientId);

        transport.send(VcFrame.encodeHandshakeAck(clientId,
                VcFrame.SAMPLE_RATE, VcFrame.CHANNELS, frameSamples));
    }

    /**
     * Handle an AUDIO frame — decode and write into the session's Buffer 1.
     */
    private void handleAudio(VcServerTransport transport, byte[] data) {
        VcClientSession session = findSessionByTransport(transport);
        if (session == null) {
            LOG.warn("VC: AUDIO from unknown session — ignoring");
            return;
        }
        if (session.getCurrentRoom() == null) {
            // Client is not in a room — audio is meaningless
            return;
        }
        float[] samples = VcFrame.extractSamples(data);
        session.onAudioFrame(samples);
    }

    /**
     * Handle a CONTROL frame.
     */
    private void handleControl(VcServerTransport transport, byte[] data) {
        VcFrame.ControlData ctrl = VcFrame.decodeControl(data);
        VcClientSession session = findSessionByTransport(transport);

        switch (ctrl.controlCode()) {
            case VcFrame.CTRL_JOIN_ROOM -> {
                if (session == null) {
                    sendError(transport, VcFrame.ERR_INVALID_STATE, "{\"message\":\"Not handshaked\"}");
                    return;
                }
                // Parse roomId from JSON body
                String roomId = extractJsonField(ctrl.jsonBody(), "roomId");
                VcRoom room = rooms.get(roomId);
                if (room == null) {
                    sendControlAck(transport, ctrl.controlCode(), false,
                            String.format("{\"message\":\"Unknown room: %s\"}", roomId));
                    return;
                }
                if (room.getParticipantCount() >= config.getMaxClientsPerRoom()) {
                    transport.send(VcFrame.encodeError(VcFrame.ERR_ROOM_FULL,
                            "{\"message\":\"Room is full\"}"));
                    return;
                }
                session.joinRoom(room);
                String participants = String.join(",", room.getParticipantNames());
                event("room", "join", session.getNickname() + " joined room '" + room.getName() + "' (" + roomId + ")");
                sendControlAck(transport, ctrl.controlCode(), true,
                        String.format("{\"roomId\":\"%s\",\"participants\":[\"%s\"]}",
                                roomId, participants));
            }

            case VcFrame.CTRL_LEAVE_ROOM -> {
                if (session == null) return;
                VcRoom leftRoom = session.getCurrentRoom();
                session.leaveRoom();
                if (leftRoom != null) {
                    event("room", "leave", session.getNickname() + " left room '" + leftRoom.getName() + "'");
                }
                sendControlAck(transport, ctrl.controlCode(), true, "{}");
            }

            case VcFrame.CTRL_MUTE -> {
                if (session == null) return;
                session.setMuted(true);
                sendControlAck(transport, ctrl.controlCode(), true, "{}");
            }

            case VcFrame.CTRL_UNMUTE -> {
                if (session == null) return;
                session.setMuted(false);
                sendControlAck(transport, ctrl.controlCode(), true, "{}");
            }

            case VcFrame.CTRL_LIST_ROOMS -> {
                StringBuilder sb = new StringBuilder("{\"rooms\":[");
                boolean first = true;
                for (VcRoom room : rooms.values()) {
                    if (!first) sb.append(",");
                    first = false;
                    sb.append(String.format("{\"id\":\"%s\",\"name\":\"%s\",\"clients\":%d}",
                            room.getId(), room.getName(), room.getParticipantCount()));
                }
                sb.append("]}");
                sendControlAck(transport, ctrl.controlCode(), true, sb.toString());
            }

            case VcFrame.CTRL_CREATE_ROOM -> {
                if (session == null) {
                    sendError(transport, VcFrame.ERR_INVALID_STATE, "{\"message\":\"Not handshaked\"}");
                    return;
                }
                String roomName = extractJsonField(ctrl.jsonBody(), "name");
                String roomId = UUID.randomUUID().toString().substring(0, 8);
                VcRoom room = new VcRoom(roomId, roomName, config.getFrameSamples());
                rooms.put(roomId, room);
                LOG.infof("VC: room created — id=%s, name=%s", roomId, roomName);
                event("room", "created", "Room '" + roomName + "' created (" + roomId + ") by " + session.getNickname());
                sendControlAck(transport, ctrl.controlCode(), true,
                        String.format("{\"roomId\":\"%s\"}", roomId));
            }

            case VcFrame.CTRL_PING -> {
                if (session != null) {
                    session.updateHeartbeat();
                }
                sendControlAck(transport, ctrl.controlCode(), true,
                        String.format("{\"serverTime\":%d}", System.currentTimeMillis()));
            }

            case VcFrame.CTRL_DISCONNECT -> {
                if (session != null) {
                    LOG.infof("VC: %s requested disconnect", session.getNickname());
                    cleanupSession(session);
                }
            }

            default -> LOG.warnf("VC: unknown control code 0x%02X", ctrl.controlCode());
        }
    }

    // ── Cleanup ────────────────────────────────────────────────────

    /**
     * Clean up a session: remove from room, remove from session map, close transport.
     *
     * @param session the session to clean up
     */
    private void cleanupSession(VcClientSession session) {
        session.leaveRoom();
        sessions.remove(session.getClientId());
        // Close transport if not already closed
        try {
            session.getTransport().close();
        } catch (Exception e) {
            LOG.debugf("Transport already closed for %s", session.getClientId());
        }
    }

    // ── Helpers ────────────────────────────────────────────────────

    /**
     * Find a session by its transport.
     */
    private VcClientSession findSessionByTransport(VcServerTransport transport) {
        for (VcClientSession session : sessions.values()) {
            if (session.getTransport() == transport) {
                return session;
            }
        }
        return null;
    }

    /**
     * Send a CONTROL_ACK frame.
     */
    private void sendControlAck(VcServerTransport transport, byte controlCode, boolean success, String json) {
        transport.send(VcFrame.encodeControlAck(controlCode, success, json));
    }

    /**
     * Send an ERROR frame.
     */
    private void sendError(VcServerTransport transport, byte errorCode, String json) {
        transport.send(VcFrame.encodeError(errorCode, json));
    }

    /**
     * Extract a string field from a JSON body (simple parser — no nested objects).
     *
     * @param json JSON string
     * @param field field name to extract
     * @return the field value, or null if not found
     */
    private static String extractJsonField(String json, String field) {
        // Simple JSON field extraction — avoids pulling in Jackson for simple control bodies
        String search = "\"" + field + "\":\"";
        int start = json.indexOf(search);
        if (start < 0) return null;
        start += search.length();
        int end = json.indexOf("\"", start);
        if (end < 0) return null;
        return json.substring(start, end);
    }

    // ── Event log ──────────────────────────────────────────────────

    private void event(String category, String action, String detail) {
        Event e = new Event(Instant.now(), category, action, detail);
        events.add(e);
        while (events.size() > MAX_EVENTS) {
            events.remove(0);
        }
    }

    public record Event(Instant time, String category, String action, String detail) {}

    public List<Event> getEvents() {
        return Collections.unmodifiableList(new ArrayList<>(events));
    }

    // ── Accessors (for testing/monitoring) ─────────────────────────

    public boolean isEnabled() {
        return vcEnabled;
    }

    public boolean isRunning() {
        return running;
    }

    public Map<String, VcRoom> getRooms() {
        return rooms;
    }

    public Map<String, VcClientSession> getSessions() {
        return sessions;
    }

    public int getSessionCount() {
        return sessions.size();
    }

    public int getRoomCount() {
        return rooms.size();
    }
}