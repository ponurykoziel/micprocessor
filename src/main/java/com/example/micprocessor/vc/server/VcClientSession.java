package com.example.micprocessor.vc.server;

import com.example.micprocessor.vc.protocol.VcFrame;
import com.example.micprocessor.vc.transport.VcServerTransport;

import org.jboss.logging.Logger;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Server-side per-connection state for a voice chat client.
 * <p>
 * Each connected client has one {@code VcClientSession} that holds:
 * <ul>
 *   <li>Client ID (server-assigned)</li>
 *   <li>Nickname (from handshake)</li>
 *   <li>Transport (for sending frames back to the client)</li>
 *   <li>Current room (nullable — client may not be in a room yet)</li>
 *   <li>{@link VcPlayoutBuffer} — smooths bursty frame arrival</li>
 *   <li>Send sequence number</li>
 *   <li>Mute flag and heartbeat timestamp</li>
 * </ul>
 * </p>
 */
public class VcClientSession {

    private static final Logger LOG = Logger.getLogger(VcClientSession.class);

    private final String clientId;
    private final String nickname;
    private final VcServerTransport transport;

    private VcRoom currentRoom;

    /** Playout buffer — absorbs jitter, feeds the tick scheduler at a steady rate. */
    private final VcPlayoutBuffer playoutBuffer;

    private final AtomicInteger sendSeq = new AtomicInteger(0);
    private volatile boolean muted = false;
    private volatile long lastHeartbeat;
    private final long connectedSince;

    /**
     * @param clientId server-assigned unique client ID
     * @param nickname client nickname from handshake
     * @param transport per-connection transport
     * @param frameSize samples per frame (480 for protocol v1)
     * @param playoutCapacity max frames in the playout ring buffer
     * @param playoutPredelayFrames minimum frames before playback starts
     */
    public VcClientSession(String clientId, String nickname, VcServerTransport transport,
                           int frameSize, int playoutCapacity, int playoutPredelayFrames) {
        this.clientId = clientId;
        this.nickname = nickname;
        this.transport = transport;
        this.playoutBuffer = new VcPlayoutBuffer(frameSize, playoutCapacity, playoutPredelayFrames);
        this.lastHeartbeat = System.currentTimeMillis();
        this.connectedSince = System.currentTimeMillis();
    }

    /**
     * Convenience constructor with default playout buffer settings.
     */
    public VcClientSession(String clientId, String nickname, VcServerTransport transport, int frameSize) {
        this(clientId, nickname, transport, frameSize, 100, 10);
    }

    // ── Audio frame handling ───────────────────────────────────────

    /**
     * Handle an incoming audio frame from this client.
     * Called by the message handler thread when an AUDIO frame arrives.
     * Writes into the playout buffer for smooth, steady consumption.
     *
     * @param samples float32 PCM samples
     */
    public void onAudioFrame(float[] samples) {
        playoutBuffer.write(samples);
    }

    /**
     * Get the next audio frame from the playout buffer for mixing.
     * Called by the tick scheduler. Returns null if the buffer hasn't
     * reached the predelay threshold yet, or if it's empty (underrun).
     *
     * @return audio frame or null
     */
    public float[] getNextFrame() {
        return playoutBuffer.read();
    }

    /**
     * @return true if the playout buffer has reached the predelay threshold
     */
    public boolean isPlayoutReady() {
        return playoutBuffer.isReady();
    }

    /**
     * Write the mixed output frame and send it to the client.
     *
     * @param mixedSamples the mix-minus output for this client
     */
    public void sendOutput(float[] mixedSamples) {
        int seq = sendSeq.getAndUpdate(s -> (s + 1) % VcFrame.SEQ_WRAP);
        byte[] frame = VcFrame.encodeAudioFrame(seq, mixedSamples);
        transport.send(frame);
    }

    // ── Room management ────────────────────────────────────────────

    /**
     * Join a room.
     *
     * @param room the room to join
     */
    public void joinRoom(VcRoom room) {
        leaveRoom();
        this.currentRoom = room;
        room.addParticipant(this);
    }

    /**
     * Leave the current room (if any).
     */
    public void leaveRoom() {
        if (currentRoom != null) {
            currentRoom.removeParticipant(this);
            currentRoom = null;
        }
    }

    /**
     * @return the current room, or null if not in a room
     */
    public VcRoom getCurrentRoom() {
        return currentRoom;
    }

    // ── Mute ───────────────────────────────────────────────────────

    public boolean isMuted() {
        return muted;
    }

    public void setMuted(boolean muted) {
        this.muted = muted;
    }

    // ── Heartbeat ──────────────────────────────────────────────────

    /**
     * Update the last heartbeat timestamp to now.
     */
    public void updateHeartbeat() {
        this.lastHeartbeat = System.currentTimeMillis();
    }

    /**
     * @return timestamp of the last heartbeat (PING) from this client
     */
    public long getLastHeartbeat() {
        return lastHeartbeat;
    }

    /**
     * @return timestamp when this session was created (connected)
     */
    public long getConnectedSince() {
        return connectedSince;
    }

    /**
     * @return remote address from the transport
     */
    public String getRemoteAddress() {
        return transport.getRemoteAddress();
    }

    /**
     * Check if this session has timed out.
     *
     * @param timeoutMs heartbeat timeout in milliseconds
     * @return true if the session has timed out
     */
    public boolean isTimedOut(long timeoutMs) {
        return (System.currentTimeMillis() - lastHeartbeat) > timeoutMs;
    }

    // ── Connectivity ───────────────────────────────────────────────

    /**
     * Check if the underlying transport is still connected.
     *
     * @return true if connected
     */
    public boolean isConnected() {
        return transport != null;
    }

    /**
     * @return the transport for this session
     */
    public VcServerTransport getTransport() {
        return transport;
    }

    /**
     * @return the playout buffer for monitoring
     */
    public VcPlayoutBuffer getPlayoutBuffer() {
        return playoutBuffer;
    }

    // ── Identity ───────────────────────────────────────────────────

    public String getClientId() {
        return clientId;
    }

    public String getNickname() {
        return nickname;
    }

    @Override
    public String toString() {
        return "VcClientSession{clientId='" + clientId + "', nickname='" + nickname
                + "', room=" + (currentRoom != null ? currentRoom.getId() : "none")
                + ", muted=" + muted + "}";
    }
}
