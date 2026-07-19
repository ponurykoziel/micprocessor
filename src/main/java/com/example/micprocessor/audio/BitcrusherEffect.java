package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bitcrusher — reduces sample rate and bit depth for lo-fi crunch.
 * <p>
 * Params: bits (2–16), rate (200–44100 Hz), mix (0–100%).
 * </p>
 */
public class BitcrusherEffect implements AudioEffect {

    private int bits = 8;              // 2–16
    private double crushRate = 8000;   // 200–44100 Hz

    private boolean bypass;
    private double mix = 50;
    private final TrimFilter trim = new TrimFilter();

    private double holdSample;
    private double phase;
    private double sampleRate = 44100;

    @Override public TrimFilter getTrimFilter() { return trim; }
    @Override
    public void setSampleRate(double sampleRate) {
        this.sampleRate = sampleRate;
        trim.setSampleRate(sampleRate);
    }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;

        double sr = sampleRate;
        double step = crushRate / sr;
        double ph = phase;
        double held = holdSample;
        int levels = 1 << (bits - 1);
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];

            ph += step;
            if (ph >= 1.0) {
                ph -= 1.0;
                // Quantize
                held = Math.round(dry * levels) / levels;
            }

            float wet = trim.processSample((float) held);
            samples[i] = dryF * dry + wetF * wet;
        }

        phase = ph;
        holdSample = held;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "bits" -> this.bits = (int) Math.max(2, Math.min(16, value));
            case "rate" -> this.crushRate = Math.max(200, Math.min(44100, value));
            case "mix" -> setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "bits" -> bits;
            case "rate" -> crushRate;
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
        m.put("bits", (double) bits);
        m.put("rate", crushRate);
        m.put("mix", mix);
        return m;
    }
}
