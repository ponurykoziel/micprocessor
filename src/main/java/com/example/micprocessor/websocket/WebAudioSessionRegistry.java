package com.example.micprocessor.websocket;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.websocket.Session;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Registry of active Web Audio WebSocket sessions.
 * <p>
 * Tracks sessions by direction (input/output) so the pipeline can find
 * the right socket to read from or write to. Single-operator model —
 * one input session and one output session at a time.
 * </p>
 */
@ApplicationScoped
public class WebAudioSessionRegistry {

    private volatile Session inputSession;
    private volatile Session outputSession;

    /** Ring buffer for incoming float32 samples from the browser. */
    private final ConcurrentLinkedQueue<float[]> inputBuffer = new ConcurrentLinkedQueue<>();
    private volatile boolean inputActive;

    public void registerInput(Session session) {
        closeInput();
        this.inputSession = session;
        this.inputActive = true;
        this.inputBuffer.clear();
    }

    public void registerOutput(Session session) {
        closeOutput();
        this.outputSession = session;
    }

    public void unregister(Session session) {
        if (session == inputSession) {
            inputSession = null;
            inputActive = false;
        }
        if (session == outputSession) {
            outputSession = null;
        }
    }

    public Session getInputSession() { return inputSession; }
    public Session getOutputSession() { return outputSession; }

    // ── Input buffer (browser → server) ──────────────────────────

    public void pushInput(float[] samples) {
        if (inputActive) {
            // Drop oldest if buffer grows too large (backpressure)
            while (inputBuffer.size() > 32) {
                inputBuffer.poll();
            }
            inputBuffer.offer(samples);
        }
    }

    public float[] pollInput() {
        return inputBuffer.poll();
    }

    public boolean isInputActive() { return inputActive; }

    // ── Cleanup ──────────────────────────────────────────────────

    public void closeInput() {
        inputActive = false;
        inputBuffer.clear();
        if (inputSession != null && inputSession.isOpen()) {
            try { inputSession.close(); } catch (Exception ignored) {}
        }
        inputSession = null;
    }

    public void closeOutput() {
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
