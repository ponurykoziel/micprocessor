package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Simple gain stage. Multiplies every sample by a linear gain factor.
 */
public class GainEffect implements AudioEffect {

    private double gainDb = 0.0;  // -24 to +24
    private double gainLinear = 1.0;
    private boolean bypass;
    private double mix = 100;     // 0–100
    private final TrimFilter trim = new TrimFilter();

    @Override
    public TrimFilter getTrimFilter() { return trim; }

    @Override
    public void setSampleRate(double sampleRate) { trim.setSampleRate(sampleRate); }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;
        float g = (float) gainLinear;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];
            float wet = trim.processSample(dry * g);
            samples[i] = dryF * dry + wetF * wet;
        }
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "gainDb" -> {
                this.gainDb = Math.max(-24, Math.min(24, value));
                this.gainLinear = Math.pow(10.0, gainDb / 20.0);
            }
            case "mix" -> setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "gainDb" -> gainDb;
            case "mix" -> mix;
            default -> 0;
        };
    }

    @Override
    public void setBypass(boolean bypass) { this.bypass = bypass; }

    @Override
    public boolean isBypassed() { return bypass; }

    @Override
    public void setMix(double mix) { this.mix = Math.max(0, Math.min(100, mix)); }

    @Override
    public double getMix() { return mix; }

    @Override
    public Map<String, Double> getParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("gainDb", gainDb);
        m.put("mix", mix);
        return m;
    }
}
