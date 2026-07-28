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
 *   <li>Triple-buffered frame storage for tick-based mixing</li>
 *   <li>Send/receive sequence numbers</li>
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

    // ── Triple-buffered frame storage ──────────────────────────────
    /** Buffer 1: incoming frame slot, written by onAudioFrame handler. */
    private float[] incomingFrame;
    /** Buffer 2: processing buffer, swapped from Buffer 1 at each tick. */
    private float[] processingFrame;
    /** Buffer 3: output buffer — the mixed result to send back. */
    private float[] outputFrame;

    private final AtomicInteger sendSeq = new AtomicInteger(0);
    private volatile boolean muted = false;
    private volatile long lastHeartbeat;

    /**
     * @param clientId server-assigned unique client ID
     * @param nickname client nickname from handshake
     * @param transport per-connection transport
     * @param frameSize samples per frame (480 for protocol v1)
     */
    public VcClientSession(String clientId, String nickname, VcServerTransport transport, int frameSize) {
        this.clientId = clientId;
        this.nickname = nickname;
        this.transport = transport;
        this.incomingFrame = new float[frameSize];
        this.processingFrame = null;
        this.outputFrame = new float[frameSize];
        this.lastHeartbeat = System.currentTimeMillis();
    }

    // ── Audio frame handling ───────────────────────────────────────

    /**
     * Handle an incoming audio frame from this client.
     * Called by the message handler thread when an AUDIO frame arrives.
     *
     * @param samples float32 PCM samples
     */
    public void onAudioFrame(float[] samples) {
        synchronized (this) {
            System.arraycopy(samples, 0, incomingFrame, 0,
                    Math.min(samples.length, incomingFrame.length));
        }
    }

    /**
     * Swap Buffer 1 → Buffer 2 and reset Buffer 1.
     * Called by the tick scheduler at the start of each mix cycle.
     */
    public synchronized void swapToProcessing() {
        processingFrame = incomingFrame;
        incomingFrame = new float[incomingFrame.length];
    }

    /**
     * Get the current processing frame (Buffer 2).
     * Returns null if no frame has been received since the last swap.
     *
     * @return processing frame or null
     */
    public synchronized float[] getProcessingFrame() {
        return processingFrame;
    }

    /**
     * Write the mixed output frame to Buffer 3 and send it to the client.
     *
     * @param mixedSamples the mix-minus output for this client
     */
    public void sendOutput(float[] mixedSamples) {
        System.arraycopy(mixedSamples, 0, outputFrame, 0,
                Math.min(mixedSamples.length, outputFrame.length));

        int seq = sendSeq.getAndUpdate(s -> (s + 1) % VcFrame.SEQ_WRAP);
        byte[] frame = VcFrame.encodeAudioFrame(seq, outputFrame);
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