package com.example.micprocessor.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.websocket.*;
import jakarta.websocket.server.ServerEndpoint;
import org.jboss.logging.Logger;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;

/**
 * Bidirectional WebSocket endpoint for Web Audio streaming.
 * <p>
 * Protocol:
 * <ol>
 *   <li>Browser sends JSON handshake: {@code {"sampleRate":44100,"channels":1,"direction":"input"|"output"|"both"}}</li>
 *   <li>Server responds with JSON ack: {@code {"status":"ok","sampleRate":44100,"channels":1}}</li>
 *   <li>After handshake, all messages are binary float32 PCM, little-endian</li>
 * </ol>
 * </p>
 */
@ServerEndpoint("/ws/audio")
@ApplicationScoped
public class WebAudioSocket {

    private static final Logger LOG = Logger.getLogger(WebAudioSocket.class);

    @Inject
    WebAudioSessionRegistry registry;

    @Inject
    ObjectMapper objectMapper;

    @OnOpen
    public void onOpen(Session session) {
        LOG.infof("WebSocket opened: %s", session.getId());
        session.setMaxBinaryMessageBufferSize(256 * 1024); // 256KB
        session.setMaxTextMessageBufferSize(4096);
    }

    @OnMessage
    public void onText(String message, Session session) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> handshake = objectMapper.readValue(message, Map.class);
            String direction = (String) handshake.getOrDefault("direction", "both");
            Number sampleRateNum = (Number) handshake.get("sampleRate");
            double sampleRate = sampleRateNum != null ? sampleRateNum.doubleValue() : 44100;
            Number channelsNum = (Number) handshake.get("channels");
            int channels = channelsNum != null ? channelsNum.intValue() : 1;

            LOG.infof("WebSocket handshake: direction=%s, sampleRate=%.0f, channels=%d, session=%s",
                    direction, sampleRate, channels, session.getId());

            // Store the browser's actual sample rate for the pipeline
            registry.setHandshakeSampleRate(sampleRate);

            switch (direction) {
                case "input":
                    registry.registerInput(session);
                    break;
                case "output":
                    registry.registerOutput(session);
                    break;
                case "both":
                    registry.registerInput(session);
                    registry.registerOutput(session);
                    break;
                default:
                    session.getAsyncRemote().sendText("{\"error\":\"Invalid direction: " + direction + "\"}");
                    return;
            }

            String ack = String.format("{\"status\":\"ok\",\"sampleRate\":%.0f,\"channels\":%d}", sampleRate, channels);
            session.getAsyncRemote().sendText(ack);
        } catch (Exception e) {
            LOG.error("Handshake failed", e);
            try {
                session.getAsyncRemote().sendText("{\"error\":\"" + e.getMessage() + "\"}");
            } catch (Exception ignored) {}
        }
    }

    @OnMessage
    public void onBinary(ByteBuffer data, Session session) {
        // Incoming float32 PCM from browser
        float[] samples = new float[data.remaining() / 4];
        data.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(samples);
        registry.pushInput(samples);
    }

    @OnClose
    public void onClose(Session session) {
        LOG.infof("WebSocket closed: %s", session.getId());
        registry.unregister(session);
    }

    @OnError
    public void onError(Session session, Throwable error) {
        LOG.errorf(error, "WebSocket error: %s", session.getId());
        registry.unregister(session);
    }
}
