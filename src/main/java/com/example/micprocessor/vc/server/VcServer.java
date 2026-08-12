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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

    /** Room-to-room routing: key = "sourceId→targetId", value = 0.0–1.0 level. */
    private final Map<String, Float> routeLevels = new ConcurrentHashMap<>();

    /** Cached mix-sums from pass 1 of the tick, keyed by room ID. */
    private final Map<String, float[]> roomMixSums = new ConcurrentHashMap<>();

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
     * Two-pass tick: pass 1 computes and caches mix-sums, pass 2 injects
     * routed audio, applies room effects, and broadcasts.
     */
    private void tick() {
        try {
            int frameSamples = config.getFrameSamples();

            // ── Pass 1: compute mix-sums for all rooms ──────────────
            for (VcRoom room : rooms.values()) {
                float[] mixSum = computeMixSum(room);
                if (mixSum != null) {
                    roomMixSums.put(room.getId(), mixSum);
                } else {
                    roomMixSums.remove(room.getId());
                }
            }

            // ── Pass 2: inject routes, apply effects, broadcast ────
            // Snapshot routes for this tick (thread-safe)
            Map<String, Float> routesSnapshot = new HashMap<>(routeLevels);

            for (VcRoom room : rooms.values()) {
                float[] mixSum = roomMixSums.get(room.getId());
                if (mixSum == null) {
                    mixSum = new float[frameSamples];
                }

                // Inject routed audio from other rooms
                float[] injected = new float[frameSamples];
                boolean hasInjected = false;
                for (var entry : routesSnapshot.entrySet()) {
                    String[] parts = entry.getKey().split("→", 2);
                    if (parts.length != 2) continue;
                    String sourceId = parts[0];
                    String targetId = parts[1];
                    if (!targetId.equals(room.getId())) continue;

                    float level = entry.getValue();
                    float[] sourceMix = roomMixSums.get(sourceId);
                    if (sourceMix != null) {
                        for (int j = 0; j < frameSamples; j++) {
                            injected[j] += sourceMix[j] * level;
                        }
                        hasInjected = true;
                    }
                }

                // Merge injected audio into mix sum
                if (hasInjected) {
                    for (int j = 0; j < frameSamples; j++) {
                        mixSum[j] += injected[j];
                    }
                }

                // Broadcast with the augmented mix sum
                room.mixAndBroadcastWithMixSum(mixSum);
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

    /**
     * Compute the mix-sum for a room (pass 1). Returns null if the room
     * has no active participants.
     */
    private float[] computeMixSum(VcRoom room) {
        if (room.getParticipantCount() == 0) return null;

        int frameSamples = config.getFrameSamples();
        float[] mixSum = new float[frameSamples];
        boolean hasAudio = false;

        for (VcClientSession p : room.getParticipants()) {
            if (p.isMuted()) continue;
            float[] frame = p.getNextFrame();
            if (frame != null) {
                for (int j = 0; j < frameSamples; j++) {
                    mixSum[j] += frame[j];
                }
                hasAudio = true;
            }
        }

        return hasAudio ? mixSum : null;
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

    // ── Room management (REST) ─────────────────────────────────────

    /**
     * Create a new room.
     *
     * @param name room name
     * @return the created room
     */
    public VcRoom createRoom(String name) {
        String roomId = UUID.randomUUID().toString().substring(0, 8);
        VcRoom room = new VcRoom(roomId, name, config.getFrameSamples());
        rooms.put(roomId, room);
        LOG.infof("VC: room created — id=%s, name=%s", roomId, name);
        event("room", "created", "Room '" + name + "' created (" + roomId + ")");
        return room;
    }

    /**
     * Delete a room. Refuses if the room has participants.
     *
     * @param roomId the room ID to delete
     * @return true if deleted, false if not found
     * @throws IllegalStateException if the room has participants
     */
    public boolean deleteRoom(String roomId) {
        VcRoom room = rooms.get(roomId);
        if (room == null) return false;
        if (room.getParticipantCount() > 0) {
            throw new IllegalStateException("Room has " + room.getParticipantCount() + " participant(s) — cannot delete");
        }
        rooms.remove(roomId);
        LOG.infof("VC: room deleted — id=%s, name=%s", roomId, room.getName());
        event("room", "deleted", "Room '" + room.getName() + "' deleted (" + roomId + ")");
        return true;
    }

    // ── Session management (REST) ──────────────────────────────────

    /**
     * Get a session by client ID.
     *
     * @param clientId the client ID
     * @return the session, or null if not found
     */
    public VcClientSession getSession(String clientId) {
        return sessions.get(clientId);
    }

    /**
     * Kick a session by client ID.
     *
     * @param clientId the client ID
     * @return true if kicked, false if not found
     */
    public boolean kickSession(String clientId) {
        VcClientSession session = sessions.get(clientId);
        if (session == null) return false;
        LOG.infof("VC: kicking session %s (%s)", session.getNickname(), clientId);
        event("session", "kicked", session.getNickname() + " (" + clientId + ") kicked");
        cleanupSession(session);
        return true;
    }

    // ── Room-to-room routing ────────────────────────────────────────

    /**
     * Add a route from one room to another with a given level.
     *
     * @param sourceId source room ID
     * @param targetId target room ID
     * @param level    send level 0.0–1.0
     * @throws IllegalArgumentException if self-loop or cycle detected
     */
    public void addRoute(String sourceId, String targetId, float level) {
        if (sourceId.equals(targetId)) {
            throw new IllegalArgumentException("Self-loop not allowed: " + sourceId + " → " + targetId);
        }
        if (!rooms.containsKey(sourceId)) {
            throw new IllegalArgumentException("Source room not found: " + sourceId);
        }
        if (!rooms.containsKey(targetId)) {
            throw new IllegalArgumentException("Target room not found: " + targetId);
        }
        if (level < 0f || level > 1f) {
            throw new IllegalArgumentException("Level must be 0.0–1.0, got " + level);
        }

        // BFS loop detection: can targetId reach sourceId via existing routes?
        if (wouldCreateCycle(sourceId, targetId)) {
            throw new IllegalArgumentException(
                    "Cycle detected: adding " + sourceId + " → " + targetId
                    + " would create a loop");
        }

        String key = sourceId + "→" + targetId;
        routeLevels.put(key, level);
        LOG.infof("VC: route added — %s → %s (level=%.2f)", sourceId, targetId, level);
        event("route", "added", sourceId + " → " + targetId + " (level=" + String.format("%.2f", level) + ")");
    }

    /**
     * Remove a route from source to target.
     *
     * @param sourceId source room ID
     * @param targetId target room ID
     * @return true if removed, false if not found
     */
    public boolean removeRoute(String sourceId, String targetId) {
        String key = sourceId + "→" + targetId;
        Float removed = routeLevels.remove(key);
        if (removed != null) {
            LOG.infof("VC: route removed — %s → %s", sourceId, targetId);
            event("route", "removed", sourceId + " → " + targetId);
            return true;
        }
        return false;
    }

    /**
     * Get all routes where the given room is the target.
     *
     * @param targetId target room ID
     * @return map of sourceId → level
     */
    public Map<String, Float> getRoutesTo(String targetId) {
        Map<String, Float> result = new LinkedHashMap<>();
        for (var entry : routeLevels.entrySet()) {
            String[] parts = entry.getKey().split("→", 2);
            if (parts.length == 2 && parts[1].equals(targetId)) {
                result.put(parts[0], entry.getValue());
            }
        }
        return result;
    }

    /**
     * Get all routes (for monitoring).
     *
     * @return map of "sourceId→targetId" → level
     */
    public Map<String, Float> getAllRoutes() {
        return new LinkedHashMap<>(routeLevels);
    }

    /**
     * BFS check: would adding sourceId → targetId create a cycle?
     * Starting from targetId, follow all outgoing routes. If sourceId
     * is reachable, the new route would create a cycle.
     */
    private boolean wouldCreateCycle(String sourceId, String targetId) {
        Set<String> visited = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(targetId);
        visited.add(targetId);

        while (!queue.isEmpty()) {
            String current = queue.poll();
            for (var entry : routeLevels.entrySet()) {
                String[] parts = entry.getKey().split("→", 2);
                if (parts.length != 2) continue;
                if (parts[0].equals(current)) {
                    String next = parts[1];
                    if (next.equals(sourceId)) {
                        return true; // cycle!
                    }
                    if (!visited.contains(next)) {
                        visited.add(next);
                        queue.add(next);
                    }
                }
            }
        }
        return false;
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