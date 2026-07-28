package com.example.micprocessor.vc.transport;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnMessage;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.ServerEndpoint;

import org.jboss.logging.Logger;

import java.nio.ByteBuffer;

/**
 * Server-side WebSocket endpoint for voice chat.
 * <p>
 * Accepts incoming WebSocket connections at {@code /ws/vc} and creates a
 * {@link WebSocketVcServerTransport} for each connection, then hands it off
 * to the {@link com.example.micprocessor.vc.server.VcServer} orchestrator.
 * </p>
 * <p>
 * This endpoint handles only binary messages — all VC frames are binary.
 * Text messages are ignored.
 * </p>
 */
@ServerEndpoint("/ws/vc")
@ApplicationScoped
public class WebSocketVcServerEndpoint {

    private static final Logger LOG = Logger.getLogger(WebSocketVcServerEndpoint.class);

    @Inject
    VcServerConnectionHandler connectionHandler;

    @OnOpen
    public void onOpen(Session session) {
        LOG.infof("VC WebSocket opened: %s (from %s)",
                session.getId(), session.getUserProperties().get("jakarta.websocket.endpoint.remoteAddress"));
        session.setMaxBinaryMessageBufferSize(256 * 1024);

        WebSocketVcServerTransport transport = new WebSocketVcServerTransport(session);
        session.getUserProperties().put("vc.transport", transport);

        // Hand off to server orchestrator
        connectionHandler.onConnect(transport);

        // Wire close callback
        transport.onClose(() -> connectionHandler.onDisconnect(transport));
    }

    @OnMessage
    public void onBinary(ByteBuffer data, Session session) {
        WebSocketVcServerTransport transport = (WebSocketVcServerTransport) session.getUserProperties().get("vc.transport");
        if (transport != null) {
            byte[] bytes = new byte[data.remaining()];
            data.get(bytes);
            transport.handleBinaryMessage(bytes);
        }
    }

    @OnClose
    public void onClose(Session session) {
        LOG.infof("VC WebSocket closed: %s", session.getId());
        WebSocketVcServerTransport transport = (WebSocketVcServerTransport) session.getUserProperties().get("vc.transport");
        if (transport != null) {
            transport.handleClose();
        }
    }
}