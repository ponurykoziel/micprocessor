package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Feed-forward compressor with envelope follower.
 * Params: threshold (-50–0 dB), ratio (1–20), attack (0.1–50 ms),
 *         release (10–1000 ms), makeup (0–24 dB).
 */
public class CompressorEffect implements AudioEffect {

    private double thresholdDb = -20;
    private double ratio = 4;
    private double attackMs = 5;
    private double releaseMs = 100;
    private double makeupDb = 6;

    private boolean bypass;
    private double mix = 100;
    private final TrimFilter trim = new TrimFilter();

    private double env;
    private double attackCoeff;
    private double releaseCoeff;
    private double makeupLinear;
    private double thresholdLinear;

    private double sampleRate = 44100;

    public CompressorEffect() { recalc(); }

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

        double atk = attackCoeff;
        double rel = releaseCoeff;
        double thresh = thresholdLinear;
        double slope = 1.0 - (1.0 / ratio);
        double mkup = makeupLinear;
        double e = env;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];
            double abs = Math.abs(dry);

            double target = abs > 1e-10 ? abs : 0;
            if (target > e) e += atk * (target - e);
            else e += rel * (target - e);

            double gain = 1.0;
            if (e > thresh) {
                double dbAbove = 20.0 * Math.log10(e / thresh);
                double grDb = dbAbove * slope;
                gain = Math.pow(10.0, -grDb / 20.0);
            }

            float wet = trim.processSample((float) (dry * gain * mkup));
            samples[i] = dryF * dry + wetF * wet;
        }

        env = e;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "threshold" -> { this.thresholdDb = Math.max(-50, Math.min(0, value)); recalc(); }
            case "ratio" -> { this.ratio = Math.max(1.0, Math.min(20.0, value)); recalc(); }
            case "attack" -> { this.attackMs = Math.max(0.1, Math.min(50, value)); recalc(); }
            case "release" -> { this.releaseMs = Math.max(10, Math.min(1000, value)); recalc(); }
            case "makeup" -> { this.makeupDb = Math.max(0, Math.min(24, value)); recalc(); }
            case "mix" -> setMix(value);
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
        m.put("ratio", ratio);
        m.put("attack", attackMs);
        m.put("release", releaseMs);
        m.put("makeup", makeupDb);
        m.put("mix", mix);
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
