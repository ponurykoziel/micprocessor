package com.example.micprocessor.websocket;

import com.example.micprocessor.audio.AdaptiveJitterBuffer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.websocket.Session;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Registry of active Web Audio WebSocket sessions.
 * <p>
 * Tracks sessions by direction (input/output) so the pipeline can find
 * the right socket to read from or write to. Single-operator model —
 * one input session and one output session at a time.
 * </p>
 * <p>
 * Input buffering uses an {@link AdaptiveJitterBuffer} (replaces the old
 * {@code ConcurrentLinkedQueue}) for proper audio buffering with age
 * expiry and overflow handling.
 * </p>
 * <p>
 * Output buffering uses a small {@link AdaptiveJitterBuffer} as a shock
 * absorber. The pipeline thread pushes frames and drains inline — no
 * separate sender thread.
 * </p>
 */
@ApplicationScoped
public class WebAudioSessionRegistry {

    private static final int FRAME_SIZE = 1024;
    private static final int INPUT_CAPACITY = 8;
    private static final long INPUT_MAX_AGE_MS = 1000;
    private static final int OUTPUT_CAPACITY = 4;
    private static final long OUTPUT_MAX_AGE_MS = 500;
    private static final int MAX_DRAIN_FRAMES = 2;

    private volatile Session inputSession;
    private volatile Session outputSession;

    /** Ring buffer for incoming float32 samples from the browser. */
    private final AdaptiveJitterBuffer inputBuffer =
            new AdaptiveJitterBuffer(FRAME_SIZE, INPUT_CAPACITY, INPUT_MAX_AGE_MS);

    /** Ring buffer for outgoing float32 samples to the browser. */
    private final AdaptiveJitterBuffer outputBuffer =
            new AdaptiveJitterBuffer(FRAME_SIZE, OUTPUT_CAPACITY, OUTPUT_MAX_AGE_MS);

    /** Browser's actual sample rate from the handshake (0 if unknown). */
    private volatile double handshakeSampleRate;

    public void registerInput(Session session) {
        closeInput();
        this.inputSession = session;
        this.inputBuffer.clear();
    }

    public void registerOutput(Session session) {
        closeOutput();
        this.outputSession = session;
        this.outputBuffer.clear();
    }

    public void unregister(Session session) {
        if (session == inputSession) {
            inputSession = null;
        }
        if (session == outputSession) {
            outputSession = null;
        }
    }

    public Session getInputSession() { return inputSession; }
    public Session getOutputSession() { return outputSession; }

    // ── Handshake sample rate ───────────────────────────────────

    public void setHandshakeSampleRate(double sampleRate) {
        this.handshakeSampleRate = sampleRate;
    }

    public double getHandshakeSampleRate() {
        return handshakeSampleRate;
    }

    // ── Input buffer (browser → server) ──────────────────────────

    public AdaptiveJitterBuffer getInputBuffer() {
        return inputBuffer;
    }

    public void pushInput(float[] samples) {
        inputBuffer.write(samples);
    }

    public float[] pollInput() {
        return inputBuffer.read();
    }

    // ── Output buffer (server → browser) ─────────────────────────

    public AdaptiveJitterBuffer getOutputBuffer() {
        return outputBuffer;
    }

    /**
     * Push processed audio into the output buffer.
     * If {@code samples.length < FRAME_SIZE}, zero-pads to FRAME_SIZE
     * before writing (AdaptiveJitterBuffer rejects mismatched frame sizes).
     */
    public void pushOutput(float[] samples) {
        if (samples.length == FRAME_SIZE) {
            outputBuffer.write(samples);
        } else {
            float[] padded = new float[FRAME_SIZE];
            int copyLen = Math.min(samples.length, FRAME_SIZE);
            System.arraycopy(samples, 0, padded, 0, copyLen);
            outputBuffer.write(padded);
        }
    }

    /**
     * Drain up to {@link #MAX_DRAIN_FRAMES} frames from the output buffer
     * and send them to the browser via WebSocket binary.
     * <p>
     * Called inline on the pipeline thread. Draining at most 2 frames
     * per call avoids flooding the async send buffer.
     * </p>
     */
    public void drainOutput() {
        Session session = outputSession;
        if (session == null || !session.isOpen()) return;

        for (int i = 0; i < MAX_DRAIN_FRAMES; i++) {
            if (outputBuffer.isEmpty()) break;
            float[] frame = outputBuffer.read();
            // Check if it's silence (all zeros) — skip sending silence
            boolean allSilent = true;
            for (float v : frame) {
                if (v != 0f) { allSilent = false; break; }
            }
            if (allSilent) continue;

            try {
                ByteBuffer bb = ByteBuffer.allocate(FRAME_SIZE * 4);
                bb.order(ByteOrder.LITTLE_ENDIAN);
                bb.asFloatBuffer().put(frame);
                session.getAsyncRemote().sendBinary(bb);
            } catch (Exception e) {
                // Session likely closed — stop draining
                break;
            }
        }
    }

    // ── Stats ───────────────────────────────────────────────────

    public long getInputOverflowCount() {
        return inputBuffer.getDroppedFrames() + inputBuffer.getExpiredFrames();
    }

    public long getOutputOverflowCount() {
        return outputBuffer.getDroppedFrames() + outputBuffer.getExpiredFrames();
    }

    public long getInputBufferedMs() {
        return inputBuffer.getBufferedMs();
    }

    public long getOutputBufferedMs() {
        return outputBuffer.getBufferedMs();
    }

    // ── Cleanup ──────────────────────────────────────────────────

    public void closeInput() {
        inputBuffer.clear();
        if (inputSession != null && inputSession.isOpen()) {
            try { inputSession.close(); } catch (Exception ignored) {}
        }
        inputSession = null;
    }

    public void closeOutput() {
        outputBuffer.clear();
        if (outputSession != null && outputSession.isOpen()) {
            try { outputSession.close(); } catch (Exception ignored) {}
        }
        outputSession = null;
    }

    public void closeAll() {
        closeInput();
        closeOutput();
    }
}
