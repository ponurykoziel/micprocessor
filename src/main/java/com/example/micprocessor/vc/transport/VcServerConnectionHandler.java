package com.example.micprocessor.vc.transport;

/**
 * Bridge between the WebSocket endpoint and the VC server orchestrator.
 * <p>
 * The endpoint calls {@link #onConnect(VcServerTransport)} when a new
 * WebSocket connection arrives, and {@link #onDisconnect(VcServerTransport)}
 * when it closes. The actual implementation is {@link com.example.micprocessor.vc.server.VcServer}
 * when VC is enabled; a no-op default is used when VC is disabled.
 * </p>
 */
public interface VcServerConnectionHandler {

    /**
     * Called when a new client connection arrives.
     *
     * @param transport per-connection transport
     */
    void onConnect(VcServerTransport transport);

    /**
     * Called when a client connection closes.
     *
     * @param transport per-connection transport
     */
    void onDisconnect(VcServerTransport transport);
}