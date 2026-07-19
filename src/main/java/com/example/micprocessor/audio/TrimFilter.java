package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Shared wet-channel trim filter: low cut (highpass) and high cut (lowpass).
 * <p>
 * One-pole filters, cheap enough to run per-effect. Each effect that wants
 * trim filtering instantiates its own {@code TrimFilter} and runs the wet
 * signal through it before the dry/wet blend.
 * </p>
 * <p>
 * Params: lowCutFreq (20–20000 Hz), highCutFreq (20–20000 Hz).
 * Defaults: lowCutFreq=20 (effectively off), highCutFreq=20000 (effectively off).
 * </p>
 */
public class TrimFilter {

    private double lowCutFreq = 20;     // 20–20000 Hz
    private double highCutFreq = 20000; // 20–20000 Hz
    private boolean bypass = true;      // off by default

    // Highpass state (low cut)
    private double hpState;
    private double hpCoeff;

    // Lowpass state (high cut)
    private double lpState;
    private double lpCoeff;

    private double sampleRate = 44100;

    public TrimFilter() {
        recalc();
    }

    /** Process {@code count} samples in-place. No-op if bypassed. */
    public void process(float[] samples, int count) {
        if (bypass) return;

        double hpc = hpCoeff;
        double lpc = lpCoeff;
        double hp = hpState;
        double lp = lpState;

        for (int i = 0; i < count; i++) {
            double x = samples[i];

            // Highpass (low cut)
            hp += hpc * (x - hp);
            double y = x - hp;

            // Lowpass (high cut)
            lp += lpc * (y - lp);
            samples[i] = (float) lp;
        }

        hpState = hp;
        lpState = lp;
    }

    /** Process a single sample. No-op if bypassed. */
    public float processSample(float x) {
        if (bypass) return x;

        double hpc = hpCoeff;
        double lpc = lpCoeff;

        // Highpass (low cut)
        hpState += hpc * (x - hpState);
        double y = x - hpState;

        // Lowpass (high cut)
        lpState += lpc * (y - lpState);
        return (float) lpState;
    }

    public void setParam(String key, double value) {
        switch (key) {
            case "lowCutFreq" -> {
                this.lowCutFreq = clamp(value, 20, 20000);
                recalc();
            }
            case "highCutFreq" -> {
                this.highCutFreq = clamp(value, 20, 20000);
                recalc();
            }
        }
    }

    public double getParam(String key) {
        return switch (key) {
            case "lowCutFreq" -> lowCutFreq;
            case "highCutFreq" -> highCutFreq;
            default -> 0;
        };
    }

    public void setBypass(boolean bypass) {
        this.bypass = bypass;
    }

    public boolean isBypassed() {
        return bypass;
    }

    public Map<String, Double> getParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("lowCutFreq", lowCutFreq);
        m.put("highCutFreq", highCutFreq);
        return m;
    }

    public void setSampleRate(double sampleRate) {
        this.sampleRate = sampleRate;
        recalc();
    }

    private void recalc() {
        double dt = 1.0 / sampleRate;

        // Highpass
        double hpRc = 1.0 / (2.0 * Math.PI * lowCutFreq);
        this.hpCoeff = dt / (hpRc + dt);

        // Lowpass
        double lpRc = 1.0 / (2.0 * Math.PI * highCutFreq);
        this.lpCoeff = dt / (lpRc + dt);
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
