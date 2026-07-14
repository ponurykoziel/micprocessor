package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Brickwall limiter with smoothed release.
 * Params: threshold (-30–0 dB), release (5–500 ms).
 */
public class LimiterEffect implements AudioEffect {

    private double thresholdDb = -3;   // dB
    private double releaseMs = 50;     // ms

    private boolean bypass;

    private double thresholdLinear;
    private double releaseCoeff;
    private double gainSmooth = 1.0;

    private double sampleRate = 44100;

    public LimiterEffect() {
        recalc();
    }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;

        double thresh = thresholdLinear;
        double rel = releaseCoeff;
        double gs = gainSmooth;

        for (int i = 0; i < count; i++) {
            double abs = Math.abs(samples[i]);

            // Instant attack: if sample exceeds threshold, reduce gain immediately
            double targetGain = abs > thresh ? thresh / abs : 1.0;

            if (targetGain < gs) {
                // Attack: instant
                gs = targetGain;
            } else {
                // Release: smooth
                gs += rel * (targetGain - gs);
            }

            samples[i] = (float) (samples[i] * gs);
        }

        gainSmooth = gs;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "threshold" -> {
                this.thresholdDb = Math.max(-30, Math.min(0, value));
                recalc();
            }
            case "release" -> {
                this.releaseMs = Math.max(5, Math.min(500, value));
                recalc();
            }
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "threshold" -> thresholdDb;
            case "release" -> releaseMs;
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
        m.put("threshold", thresholdDb);
        m.put("release", releaseMs);
        return m;
    }

    private void recalc() {
        this.thresholdLinear = Math.pow(10.0, thresholdDb / 20.0);
        this.releaseCoeff = 1.0 - Math.exp(-1.0 / (releaseMs / 1000.0 * sampleRate));
    }
}
