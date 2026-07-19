package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Brickwall limiter with smoothed release.
 * Params: threshold (-30–0 dB), release (5–500 ms).
 */
public class LimiterEffect implements AudioEffect {

    private double thresholdDb = -3;
    private double releaseMs = 50;

    private boolean bypass;
    private double mix = 100;
    private final TrimFilter trim = new TrimFilter();

    private double thresholdLinear;
    private double releaseCoeff;
    private double gainSmooth = 1.0;

    private double sampleRate = 44100;

    public LimiterEffect() { recalc(); }

    @Override public TrimFilter getTrimFilter() { return trim; }
    @Override
    public void setSampleRate(double sampleRate) {
        this.sampleRate = sampleRate;
        trim.setSampleRate(sampleRate);
        recalc();
    }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;

        double thresh = thresholdLinear;
        double rel = releaseCoeff;
        double gs = gainSmooth;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];
            double abs = Math.abs(dry);

            double targetGain = abs > thresh ? thresh / abs : 1.0;
            if (targetGain < gs) gs = targetGain;
            else gs += rel * (targetGain - gs);

            float wet = trim.processSample((float) (dry * gs));
            samples[i] = dryF * dry + wetF * wet;
        }

        gainSmooth = gs;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "threshold" -> { this.thresholdDb = Math.max(-30, Math.min(0, value)); recalc(); }
            case "release" -> { this.releaseMs = Math.max(5, Math.min(500, value)); recalc(); }
            case "mix" -> setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "threshold" -> thresholdDb;
            case "release" -> releaseMs;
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
        m.put("threshold", thresholdDb);
        m.put("release", releaseMs);
        m.put("mix", mix);
        return m;
    }

    private void recalc() {
        this.thresholdLinear = Math.pow(10.0, thresholdDb / 20.0);
        this.releaseCoeff = 1.0 - Math.exp(-1.0 / (releaseMs / 1000.0 * sampleRate));
    }
}
