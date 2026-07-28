package com.example.micprocessor.vc.transport;

import java.util.function.Consumer;

/**
 * Mock implementation of {@link VcServerTransport} for unit tests.
 * Records all sent frames and allows simulating incoming frames and close events.
 */
public class MockVcServerTransport implements VcServerTransport {

    private final String remoteAddress;
    private boolean closed = false;
    private Consumer<byte[]> messageHandler;
    private Runnable closeHandler;
    private final java.util.List<byte[]> sentFrames = new java.util.concurrent.CopyOnWriteArrayList<>();

    public MockVcServerTransport(String remoteAddress) {
        this.remoteAddress = remoteAddress;
    }

    public MockVcServerTransport() {
        this("127.0.0.1:12345");
    }

    @Override
    public void send(byte[] data) {
        sentFrames.add(data);
    }

    @Override
    public void close() {
        closed = true;
        if (closeHandler != null) {
            closeHandler.run();
        }
    }

    @Override
    public void onMessage(Consumer<byte[]> handler) {
        this.messageHandler = handler;
    }

    @Override
    public void onClose(Runnable handler) {
        this.closeHandler = handler;
    }

    @Override
    public String getRemoteAddress() {
        return remoteAddress;
    }

    // ── Test helpers ───────────────────────────────────────────────

    public void simulateIncoming(byte[] data) {
        if (messageHandler != null) {
            messageHandler.accept(data);
        }
    }

    public java.util.List<byte[]> getSentFrames() {
        return java.util.Collections.unmodifiableList(sentFrames);
    }

    public byte[] getLastSentFrame() {
        return sentFrames.isEmpty() ? null : sentFrames.get(sentFrames.size() - 1);
    }

    public int getSentFrameCount() {
        return sentFrames.size();
    }

    public boolean isClosed() {
        return closed;
    }

    public void clearSentFrames() {
        sentFrames.clear();
    }
}