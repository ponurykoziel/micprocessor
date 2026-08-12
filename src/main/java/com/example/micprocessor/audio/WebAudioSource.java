package com.example.micprocessor.audio;

import com.example.micprocessor.websocket.WebAudioSessionRegistry;

/**
 * Audio source that reads float32 PCM from a browser via WebSocket.
 * <p>
 * Samples arrive on the WebSocket thread and are pushed into an
 * {@link AdaptiveJitterBuffer} in the registry. The pipeline thread
 * reads from this buffer. On underflow, the last valid frame is
 * repeated (last-frame repeat for clock drift compensation) instead
 * of sleeping or returning silence.
 * </p>
 */
public class WebAudioSource implements AudioSource {

    private static final int FRAME_SIZE = 1024;
    private static final int BUFFER_CAPACITY = 8;
    private static final long MAX_AGE_MS = 1000;

    private final WebAudioSessionRegistry registry;
    private AudioFormatSpec format;
    private boolean running;

    /** Last valid frame read from the buffer, for clock-drift repeat. */
    private float[] lastFrame;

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

        AdaptiveJitterBuffer jb = registry.getInputBuffer();
        float[] chunk = jb.read();

        // Check if we got silence (all zeros) — underflow
        boolean isSilence = true;
        for (float v : chunk) {
            if (v != 0f) { isSilence = false; break; }
        }

        if (isSilence && lastFrame != null) {
            // Clock drift: buffer is empty, repeat last valid frame
            chunk = lastFrame;
        } else if (!isSilence) {
            // Valid frame — remember it for future repeats
            lastFrame = chunk;
        }
        // If isSilence && lastFrame == null: first call, no data yet — output silence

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
        return "Browser (Web Audio API)";
    }
}
