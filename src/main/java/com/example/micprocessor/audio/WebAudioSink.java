package com.example.micprocessor.audio;

import com.example.micprocessor.websocket.WebAudioSessionRegistry;

/**
 * Audio sink that pushes float32 PCM to a browser via WebSocket.
 * <p>
 * Processed samples are pushed into the registry's output buffer
 * and drained inline on the pipeline thread. The registry handles
 * buffering, padding, and WebSocket send.
 * </p>
 */
public class WebAudioSink implements AudioSink {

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

        // Push into the registry's output buffer (handles padding)
        registry.pushOutput(buffer);

        // Drain inline — sends up to 2 frames to the browser
        registry.drainOutput();
    }

    @Override
    public String getName() {
        return "Browser (Web Audio API)";
    }
}
