package com.example.micprocessor.vc.transport;

import jakarta.websocket.Session;

import org.jboss.logging.Logger;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.function.Consumer;

/**
 * Server-side per-connection WebSocket transport for voice chat.
 * <p>
 * Wraps a Jakarta WebSocket {@link Session}. Created by
 * {@link WebSocketVcServerEndpoint} when a new client connects.
 * </p>
 */
public class WebSocketVcServerTransport implements VcServerTransport {

    private static final Logger LOG = Logger.getLogger(WebSocketVcServerTransport.class);

    private final Session session;
    private Consumer<byte[]> messageHandler;
    private Runnable closeHandler;

    public WebSocketVcServerTransport(Session session) {
        this.session = session;
    }

    @Override
    public void send(byte[] data) {
        if (session != null && session.isOpen()) {
            session.getAsyncRemote().sendBinary(ByteBuffer.wrap(data));
        }
    }

    @Override
    public void close() {
        if (session != null && session.isOpen()) {
            try {
                session.close();
            } catch (IOException e) {
                LOG.warnf("Failed to close VC WebSocket session: %s", e.getMessage());
            }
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

    /**
     * Called by {@link WebSocketVcServerEndpoint} when a binary message arrives.
     *
     * @param data raw frame bytes
     */
    public void handleBinaryMessage(byte[] data) {
        if (messageHandler != null) {
            messageHandler.accept(data);
        }
    }

    /**
     * Called by {@link WebSocketVcServerEndpoint} when the session closes.
     */
    public void handleClose() {
        if (closeHandler != null) {
            closeHandler.run();
        }
    }

    @Override
    public String getRemoteAddress() {
        if (session != null && session.getUserProperties() != null) {
            Object addr = session.getUserProperties().get("jakarta.websocket.endpoint.remoteAddress");
            if (addr != null) {
                return addr.toString();
            }
        }
        return session != null ? session.getId() : "unknown";
    }

    /**
     * @return the underlying WebSocket session ID
     */
    public String getSessionId() {
        return session != null ? session.getId() : "unknown";
    }
}