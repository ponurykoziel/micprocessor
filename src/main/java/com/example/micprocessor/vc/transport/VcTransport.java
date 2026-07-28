package com.example.micprocessor.vc.transport;

import java.util.function.Consumer;

/**
 * Client-side transport interface for voice chat.
 * <p>
 * Abstracts the underlying network transport so that VC logic
 * is decoupled from the wire protocol (WebSocket, TCP, UDP, etc.).
 * </p>
 */
public interface VcTransport {

    /**
     * Connect to the server.
     *
     * @throws Exception if the connection fails
     */
    void connect() throws Exception;

    /**
     * Disconnect from the server.
     */
    void disconnect();

    /**
     * Send a raw frame (already encoded by {@link com.example.micprocessor.vc.protocol.VcFrame}).
     *
     * @param data encoded frame bytes
     */
    void send(byte[] data);

    /**
     * Set the callback invoked when a frame is received from the server.
     *
     * @param handler consumer for incoming frame bytes
     */
    void onMessage(Consumer<byte[]> handler);

    /**
     * Check whether the transport is currently connected.
     *
     * @return true if connected
     */
    boolean isConnected();
}