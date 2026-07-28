package com.example.micprocessor.vc.transport;

import java.util.function.Consumer;

/**
 * Mock implementation of {@link VcTransport} for unit tests.
 * Records all sent frames and allows simulating incoming frames.
 */
public class MockVcTransport implements VcTransport {

    private boolean connected = false;
    private Consumer<byte[]> messageHandler;
    private final java.util.List<byte[]> sentFrames = new java.util.concurrent.CopyOnWriteArrayList<>();

    @Override
    public void connect() {
        connected = true;
    }

    @Override
    public void disconnect() {
        connected = false;
    }

    @Override
    public void send(byte[] data) {
        sentFrames.add(data);
    }

    @Override
    public void onMessage(Consumer<byte[]> handler) {
        this.messageHandler = handler;
    }

    @Override
    public boolean isConnected() {
        return connected;
    }

    // ── Test helpers ───────────────────────────────────────────────

    /**
     * Simulate receiving a frame from the server.
     *
     * @param data raw frame bytes
     */
    public void simulateIncoming(byte[] data) {
        if (messageHandler != null) {
            messageHandler.accept(data);
        }
    }

    /**
     * @return list of all frames sent via this transport (in order)
     */
    public java.util.List<byte[]> getSentFrames() {
        return java.util.Collections.unmodifiableList(sentFrames);
    }

    /**
     * @return the last sent frame, or null if none
     */
    public byte[] getLastSentFrame() {
        return sentFrames.isEmpty() ? null : sentFrames.get(sentFrames.size() - 1);
    }

    /**
     * Clear sent frames.
     */
    public void clearSentFrames() {
        sentFrames.clear();
    }
}