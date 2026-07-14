package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Feed-forward compressor with envelope follower.
 * Params: threshold (-50–0 dB), ratio (1–20), attack (0.1–50 ms),
 *         release (10–1000 ms), makeup (0–24 dB).
 */
public class CompressorEffect implements AudioEffect {

    private double thresholdDb = -20;   // dB
    private double ratio = 4;           // :1
    private double attackMs = 5;        // ms
    private double releaseMs = 100;     // ms
    private double makeupDb = 6;        // dB

    private boolean bypass;

    // Envelope state
    private double env = 0;
    private double attackCoeff;
    private double releaseCoeff;
    private double makeupLinear;
    private double thresholdLinear;

    private double sampleRate = 44100;

    public CompressorEffect() {
        recalc();
    }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;

        double atk = attackCoeff;
        double rel = releaseCoeff;
        double thresh = thresholdLinear;
        double slope = 1.0 - (1.0 / ratio);
        double mkup = makeupLinear;
        double e = env;

        for (int i = 0; i < count; i++) {
            double abs = Math.abs(samples[i]);

            // Envelope follower
            double target = abs > 1e-10 ? abs : 0;
            if (target > e) {
                e += atk * (target - e);
            } else {
                e += rel * (target - e);
            }

            // Gain reduction
            double gain = 1.0;
            if (e > thresh) {
                double dbAbove = 20.0 * Math.log10(e / thresh);
                double grDb = dbAbove * slope;
                gain = Math.pow(10.0, -grDb / 20.0);
            }

            samples[i] = (float) (samples[i] * gain * mkup);
        }

        env = e;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "threshold" -> {
                this.thresholdDb = Math.max(-50, Math.min(0, value));
                recalc();
            }
            case "ratio" -> {
                this.ratio = Math.max(1, Math.min(20, value));
                recalc();
            }
            case "attack" -> {
                this.attackMs = Math.max(0.1, Math.min(50, value));
                recalc();
            }
            case "release" -> {
                this.releaseMs = Math.max(10, Math.min(1000, value));
                recalc();
            }
            case "makeup" -> {
                this.makeupDb = Math.max(0, Math.min(24, value));
                recalc();
            }
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "threshold" -> thresholdDb;
            case "ratio" -> ratio;
            case "attack" -> attackMs;
            case "release" -> releaseMs;
            case "makeup" -> makeupDb;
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
        m.put("ratio", ratio);
        m.put("attack", attackMs);
        m.put("release", releaseMs);
        m.put("makeup", makeupDb);
        return m;
    }

    private void recalc() {
        double sr = sampleRate;
        this.attackCoeff = 1.0 - Math.exp(-1.0 / (attackMs / 1000.0 * sr));
        this.releaseCoeff = 1.0 - Math.exp(-1.0 / (releaseMs / 1000.0 * sr));
        this.thresholdLinear = Math.pow(10.0, thresholdDb / 20.0);
        this.makeupLinear = Math.pow(10.0, makeupDb / 20.0);
    }
}
