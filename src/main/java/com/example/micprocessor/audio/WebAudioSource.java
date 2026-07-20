package com.example.micprocessor.audio;

import com.example.micprocessor.websocket.WebAudioSessionRegistry;

/**
 * Audio source that reads float32 PCM from a browser via WebSocket.
 * <p>
 * Samples arrive on the WebSocket thread and are pushed into a
 * concurrent ring buffer. The pipeline thread polls from this buffer.
 * If the buffer runs dry, the source outputs silence (no blocking —
 * the pipeline must keep running).
 * </p>
 */
public class WebAudioSource implements AudioSource {

    private final WebAudioSessionRegistry registry;
    private AudioFormatSpec format;
    private boolean running;

    public WebAudioSource(WebAudioSessionRegistry registry) {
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
        registry.closeInput();
    }

    @Override
    public int read(float[] buffer) {
        if (!running) return -1;

        float[] chunk = registry.pollInput();
        if (chunk == null) {
            // No data — output silence, keep pipeline alive
            for (int i = 0; i < buffer.length; i++) {
                buffer[i] = 0f;
            }
            return buffer.length;
        }

        int frames = Math.min(chunk.length, buffer.length);
        System.arraycopy(chunk, 0, buffer, 0, frames);
        // Zero-fill remainder if chunk was smaller than buffer
        for (int i = frames; i < buffer.length; i++) {
            buffer[i] = 0f;
        }
        return buffer.length;
    }

    @Override
    public AudioFormatSpec getFormat() {
        return format;
    }

    @Override
    public String getName() {
        return "Web (browser)";
    }
}
