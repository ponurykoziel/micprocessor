package com.example.micprocessor.vc.transport;

import java.util.function.Consumer;

/**
 * Server-side per-connection transport interface for voice chat.
 * <p>
 * Each connected client has one {@code VcServerTransport} instance that
 * wraps the underlying network session. The server orchestrator
 * ({@link com.example.micprocessor.vc.server.VcServer}) interacts with
 * clients exclusively through this interface.
 * </p>
 */
public interface VcServerTransport {

    /**
     * Send a raw frame (already encoded) to this client.
     *
     * @param data encoded frame bytes
     */
    void send(byte[] data);

    /**
     * Close this connection.
     */
    void close();

    /**
     * Set the callback invoked when a frame is received from this client.
     *
     * @param handler consumer for incoming frame bytes
     */
    void onMessage(Consumer<byte[]> handler);

    /**
     * Set the callback invoked when the client disconnects (transport-level close).
     *
     * @param handler runnable to call on close
     */
    void onClose(Runnable handler);

    /**
     * Get a human-readable identifier for the remote endpoint.
     *
     * @return remote address string (e.g. "127.0.0.1:12345")
     */
    String getRemoteAddress();
}