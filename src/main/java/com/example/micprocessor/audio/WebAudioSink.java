package com.example.micprocessor.audio;

import com.example.micprocessor.websocket.WebAudioSessionRegistry;
import jakarta.websocket.Session;
import org.jboss.logging.Logger;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Audio sink that pushes float32 PCM to a browser via WebSocket.
 * <p>
 * Processed samples are serialized as little-endian float32 and sent
 * as binary WebSocket frames. If the WebSocket is closed or the send
 * buffer is full, samples are silently dropped (no backpressure —
 * the pipeline must keep running).
 * </p>
 */
public class WebAudioSink implements AudioSink {

    private static final Logger LOG = Logger.getLogger(WebAudioSink.class);

    private final WebAudioSessionRegistry registry;
    private AudioFormatSpec format;
    private boolean running;

    public WebAudioSink(WebAudioSessionRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void open(AudioFormatSpec format) {
        this.format = format;
    }

    @Override
    public void start() {
        this.running = true;
    }

    @Override
    public void stop() {
        this.running = false;
    }

    @Override
    public void close() {
        this.running = false;
        registry.closeOutput();
    }

    @Override
    public void write(float[] buffer, int count) {
        if (!running) return;

        Session session = registry.getOutputSession();
        if (session == null || !session.isOpen()) return;

        try {
            ByteBuffer bb = ByteBuffer.allocate(count * 4);
            bb.order(ByteOrder.LITTLE_ENDIAN);
            bb.asFloatBuffer().put(buffer, 0, count);
            session.getAsyncRemote().sendBinary(bb);
        } catch (Exception e) {
            LOG.debugf("WebAudioSink send failed: %s", e.getMessage());
        }
    }

    @Override
    public String getName() {
        return "Browser (Web Audio API)";
    }
}
