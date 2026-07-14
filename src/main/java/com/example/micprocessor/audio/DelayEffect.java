package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Simple delay with feedback and dry/wet mix.
 * Params: time (50–1000 ms), feedback (0–90%), mix (0–100% wet).
 */
public class DelayEffect implements AudioEffect {

    private double timeMs = 300;       // ms
    private double feedback = 40;      // 0–90%
    private double mix = 30;           // 0–100% wet

    private boolean bypass;

    private float[] buffer;
    private int bufferSize;
    private int writePos;
    private int delaySamples;

    private double sampleRate = 44100;

    public DelayEffect() {
        allocBuffer();
    }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;

        float fb = (float) (feedback / 100.0);
        float wet = (float) (mix / 100.0);
        float dry = 1.0f - wet;
        int ds = delaySamples;
        int size = bufferSize;
        int wp = writePos;

        for (int i = 0; i < count; i++) {
            float input = samples[i];

            int rp = (wp - ds + size) % size;
            float delayed = buffer[rp];

            // Write: input + feedback * delayed
            buffer[wp] = input + fb * delayed;

            // Output: dry * input + wet * delayed
            samples[i] = dry * input + wet * delayed;

            wp = (wp + 1) % size;
        }

        writePos = wp;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "time" -> {
                this.timeMs = Math.max(50, Math.min(1000, value));
                recalcDelay();
            }
            case "feedback" -> {
                this.feedback = Math.max(0, Math.min(90, value));
            }
            case "mix" -> {
                this.mix = Math.max(0, Math.min(100, value));
            }
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "time" -> timeMs;
            case "feedback" -> feedback;
            case "mix" -> mix;
            default -> 0;
        };
    }

    @Override
    public void setBypass(boolean bypass) {
        this.bypass = bypass;
    }

    @Override
    public boolean isBypassed() {
        return bypass;
    }

    @Override
    public Map<String, Double> getParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("time", timeMs);
        m.put("feedback", feedback);
        m.put("mix", mix);
        return m;
    }

    private void allocBuffer() {
        // Max 1 second at 44100 Hz
        this.bufferSize = 44100;
        this.buffer = new float[bufferSize];
        this.writePos = 0;
        recalcDelay();
    }

    private void recalcDelay() {
        this.delaySamples = (int) (timeMs / 1000.0 * sampleRate);
        if (delaySamples < 1) delaySamples = 1;
        if (delaySamples >= bufferSize) delaySamples = bufferSize - 1;
    }
}
