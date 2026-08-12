package com.example.micprocessor.vc.client;

import com.example.micprocessor.audio.AdaptiveJitterBuffer;
import com.example.micprocessor.vc.protocol.VcFrame;
import com.example.micprocessor.vc.transport.VcTransport;

import org.jboss.logging.Logger;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Voice chat client orchestrator — manages connection, capture/playback loops,
 * and the adaptive jitter buffer.
 * <p>
 * This is a plain Java class (not a CDI bean) so it can be instantiated
 * on demand by the application or by tests. The CDI factory
 * ({@link com.example.micprocessor.vc.transport.VcTransportFactory}) creates
 * the transport and injects it.
 * </p>
 */
public class VcClient {

    private static final Logger LOG = Logger.getLogger(VcClient.class);

    private final VcTransport transport;
    private final VcClientSetup setup;
    private final AdaptiveJitterBuffer jitterBuffer;

    private volatile String clientId;
    private volatile boolean handshaked = false;
    private volatile int frameSize = VcFrame.FRAME_SAMPLES; // learned from HANDSHAKE_ACK
    private final AtomicInteger sendSeq = new AtomicInteger(0);

    /** Pending control requests waiting for ACKs, keyed by control code. */
    private final ConcurrentHashMap<Byte, CompletableFuture<VcFrame.ControlAckData>> pendingAcks = new ConcurrentHashMap<>();

    /** Capture thread — reads from mic and sends AUDIO frames. */
    private Thread captureThread;
    /** Playback thread — reads from jitter buffer and writes to speakers. */
    private Thread playbackThread;
    /** Heartbeat thread — sends PING periodically. */
    private Thread heartbeatThread;

    private volatile boolean running = false;

    /** Callback for receiving audio from the jitter buffer (set by the pipeline). */
    private Runnable onAudioReady;

    /**
     * @param transport the transport to use for connecting to the server
     * @param setup     client setup (server host, protocol version, nickname)
     */
    public VcClient(VcTransport transport, VcClientSetup setup) {
        this.transport = transport;
        this.setup = setup;
        this.jitterBuffer = new AdaptiveJitterBuffer(VcFrame.FRAME_SAMPLES);
    }

    /** @return the server-negotiated frame size (available after handshake). */
    public int getFrameSize() {
        return frameSize;
    }

    // ── Connection ─────────────────────────────────────────────────

    /**
     * Connect to the server and perform handshake.
     *
     * @throws Exception if connection or handshake fails
     */
    public void connect() throws Exception {
        transport.onMessage(this::handleIncomingFrame);
        transport.connect();

        // Send HANDSHAKE
        byte[] hsFrame = VcFrame.encodeHandshake(setup.getNickname(), setup.getProtocolVersion());
        transport.send(hsFrame);
        LOG.infof("VC client: handshake sent (nickname=%s, protocolVersion=%d)",
                setup.getNickname(), setup.getProtocolVersion());

        // Wait for HANDSHAKE_ACK (synchronous — the message handler will set clientId)
        // In a real implementation, we'd use a CompletableFuture with a timeout
        long deadline = System.currentTimeMillis() + 10_000;
        while (!handshaked && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        if (!handshaked) {
            throw new RuntimeException("VC client: handshake timeout");
        }
        LOG.infof("VC client: handshake complete — clientId=%s", clientId);
    }

    /**
     * Disconnect from the server.
     */
    public void disconnect() {
        running = false;
        if (transport.isConnected()) {
            // Send DISCONNECT control
            transport.send(VcFrame.encodeControl(VcFrame.CTRL_DISCONNECT, "{}"));
        }
        transport.disconnect();
        jitterBuffer.clear();
        LOG.info("VC client: disconnected");
    }

    // ── Audio I/O ──────────────────────────────────────────────────

    /**
     * Send an audio frame to the server (called by the capture loop).
     *
     * @param samples float32 PCM samples (480 for v1)
     */
    public void sendAudio(float[] samples) {
        if (!handshaked || !transport.isConnected()) return;
        int seq = sendSeq.getAndUpdate(s -> (s + 1) % VcFrame.SEQ_WRAP);
        transport.send(VcFrame.encodeAudioFrame(seq, samples));
    }

    /**
     * Read the next audio frame from the jitter buffer (called by the playback loop).
     *
     * @return audio samples (frameSize floats), or silence if buffer is empty
     */
    public float[] receiveAudio() {
        return jitterBuffer.read();
    }

    // ── Jitter buffer access ───────────────────────────────────────

    /**
     * Get the age of the oldest buffered frame in milliseconds.
     *
     * @return buffered milliseconds, or 0 if buffer is empty
     */
    public long getBufferedMs() {
        return jitterBuffer.getBufferedMs();
    }

    /**
     * Aggressively drain all but the most recent frame from the jitter buffer.
     * Used when local input is silent to catch up on accumulated delay.
     *
     * @return number of frames dropped
     */
    public int catchUp() {
        return jitterBuffer.catchUp();
    }

    // ── Room control ───────────────────────────────────────────────

    /**
     * Join a room.
     *
     * @param roomId the room ID to join
     * @return future that completes when the CONTROL_ACK arrives
     */
    public CompletableFuture<VcFrame.ControlAckData> joinRoom(String roomId) {
        return sendControl(VcFrame.CTRL_JOIN_ROOM,
                String.format("{\"roomId\":\"%s\"}", roomId));
    }

    /**
     * Leave the current room.
     *
     * @return future that completes when the CONTROL_ACK arrives
     */
    public CompletableFuture<VcFrame.ControlAckData> leaveRoom() {
        return sendControl(VcFrame.CTRL_LEAVE_ROOM, "{}");
    }

    /**
     * Mute the client's audio.
     *
     * @return future that completes when the CONTROL_ACK arrives
     */
    public CompletableFuture<VcFrame.ControlAckData> mute() {
        return sendControl(VcFrame.CTRL_MUTE, "{}");
    }

    /**
     * Unmute the client's audio.
     *
     * @return future that completes when the CONTROL_ACK arrives
     */
    public CompletableFuture<VcFrame.ControlAckData> unmute() {
        return sendControl(VcFrame.CTRL_UNMUTE, "{}");
    }

    /**
     * List available rooms.
     *
     * @return future that completes when the CONTROL_ACK arrives
     */
    public CompletableFuture<VcFrame.ControlAckData> listRooms() {
        return sendControl(VcFrame.CTRL_LIST_ROOMS, "{}");
    }

    /**
     * Create a new room.
     *
     * @param name the room name
     * @return future that completes when the CONTROL_ACK arrives
     */
    public CompletableFuture<VcFrame.ControlAckData> createRoom(String name) {
        return sendControl(VcFrame.CTRL_CREATE_ROOM,
                String.format("{\"name\":\"%s\"}", name));
    }

    // ── Heartbeat ──────────────────────────────────────────────────

    /**
     * Send a PING to keep the server session alive.
     */
    public void ping() {
        sendControl(VcFrame.CTRL_PING, "{}");
    }

    // ── Message handling ───────────────────────────────────────────

    /**
     * Handle an incoming frame from the server.
     *
     * @param data raw frame bytes
     */
    private void handleIncomingFrame(byte[] data) {
        if (data.length == 0) return;

        byte type = VcFrame.getType(data);
        try {
            switch (type) {
                case VcFrame.TYPE_HANDSHAKE_ACK -> {
                    VcFrame.HandshakeAckData ack = VcFrame.decodeHandshakeAck(data);
                    this.clientId = ack.clientId();
                    this.handshaked = true;
                    int newFrameSize = ack.frameSize();
                    if (newFrameSize != this.frameSize) {
                        this.frameSize = newFrameSize;
                        jitterBuffer.resize(newFrameSize);
                    }
                    LOG.infof("VC client: HANDSHAKE_ACK received — clientId=%s, sampleRate=%d, channels=%d, frameSize=%d",
                            ack.clientId(), ack.sampleRate(), ack.channels(), ack.frameSize());
                }

                case VcFrame.TYPE_AUDIO -> {
                    float[] samples = VcFrame.extractSamples(data);
                    jitterBuffer.write(samples);
                    if (onAudioReady != null) {
                        onAudioReady.run();
                    }
                }

                case VcFrame.TYPE_CONTROL_ACK -> {
                    VcFrame.ControlAckData ack = VcFrame.decodeControlAck(data);
                    CompletableFuture<VcFrame.ControlAckData> future = pendingAcks.remove(ack.controlCode());
                    if (future != null) {
                        future.complete(ack);
                    }
                    LOG.debug("VC client: CONTROL_ACK 0x" + String.format("%02X", ack.controlCode() & 0xFF) + " success=" + ack.success());
                }

                case VcFrame.TYPE_ERROR -> {
                    VcFrame.ErrorData err = VcFrame.decodeError(data);
                    LOG.errorf("VC client: ERROR 0x%02X — %s", err.errorCode(), err.jsonMessage());
                }

                default -> LOG.warnf("VC client: unknown frame type 0x%02X", type);
            }
        } catch (Exception e) {
            LOG.errorf(e, "VC client: error handling frame type 0x%02X", type);
        }
    }

    // ── Helpers ────────────────────────────────────────────────────

    /**
     * Send a CONTROL frame and return a future for the ACK.
     *
     * @param controlCode control code
     * @param jsonBody    JSON body
     * @return future that completes when the CONTROL_ACK arrives
     */
    private CompletableFuture<VcFrame.ControlAckData> sendControl(byte controlCode, String jsonBody) {
        CompletableFuture<VcFrame.ControlAckData> future = new CompletableFuture<>();
        pendingAcks.put(controlCode, future);
        transport.send(VcFrame.encodeControl(controlCode, jsonBody));
        return future;
    }

    // ── Accessors ──────────────────────────────────────────────────

    public String getClientId() {
        return clientId;
    }

    public boolean isHandshaked() {
        return handshaked;
    }

    public AdaptiveJitterBuffer getJitterBuffer() {
        return jitterBuffer;
    }

    public boolean isConnected() {
        return transport.isConnected();
    }

    /** Number of frames currently available in the jitter buffer. */
    public int availableFrames() {
        return jitterBuffer.available();
    }

    public void setOnAudioReady(Runnable callback) {
        this.onAudioReady = callback;
    }
}
