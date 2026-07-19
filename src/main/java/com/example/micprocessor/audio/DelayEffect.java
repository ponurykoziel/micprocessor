package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Simple delay with feedback and dry/wet mix.
 * Params: time (50–1000 ms), feedback (0–90%), mix (0–100% wet).
 */
public class DelayEffect implements AudioEffect {

    private double timeMs = 300;
    private double feedback = 40;
    private double mix = 30;           // 0–100% wet (effect-level mix)

    private boolean bypass;
    private final TrimFilter trim = new TrimFilter();

    private float[] buffer;
    private int bufferSize;
    private int writePos;
    private int delaySamples;

    private double sampleRate = 44100;

    public DelayEffect() { allocBuffer(); }

    @Override public TrimFilter getTrimFilter() { return trim; }
    @Override
    public void setSampleRate(double sampleRate) {
        this.sampleRate = sampleRate;
        trim.setSampleRate(sampleRate);
        recalcDelay();
    }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;

        float fb = (float) (feedback / 100.0);
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;
        int ds = delaySamples;
        int size = bufferSize;
        int wp = writePos;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];

            int rp = (wp - ds + size) % size;
            float delayed = buffer[rp];

            buffer[wp] = dry + fb * delayed;

            float wet = trim.processSample(delayed);
            samples[i] = dryF * dry + wetF * wet;

            wp = (wp + 1) % size;
        }

        writePos = wp;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "time" -> { this.timeMs = Math.max(50, Math.min(1000, value)); recalcDelay(); }
            case "feedback" -> { this.feedback = Math.max(0, Math.min(90, value)); }
            case "mix" -> { this.mix = Math.max(0, Math.min(100, value)); }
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

    @Override public void setBypass(boolean bypass) { this.bypass = bypass; }
    @Override public boolean isBypassed() { return bypass; }
    @Override public void setMix(double mix) { this.mix = Math.max(0, Math.min(100, mix)); }
    @Override public double getMix() { return mix; }

    @Override
    public Map<String, Double> getParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("time", timeMs);
        m.put("feedback", feedback);
        m.put("mix", mix);
        return m;
    }

    private void allocBuffer() {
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
