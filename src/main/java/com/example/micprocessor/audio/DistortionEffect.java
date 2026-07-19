package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Distortion with 5 modes: soft clip, hard clip, wave fold, tube, fuzz.
 * Params: drive (0–100), tone (0–100), level (0–100), mode (0–4).
 */
public class DistortionEffect implements AudioEffect {

    private double drive = 30;      // 0–100
    private double tone = 50;       // 0–100
    private double level = 80;      // 0–100
    private int mode = 1;           // 0=soft, 1=hard, 2=fold, 3=tube, 4=fuzz
    private boolean bypass;
    private double mix = 100;       // 0–100
    private final TrimFilter trim = new TrimFilter();

    // Tone filter state (simple one-pole lowpass)
    private double toneLpState;
    private double toneCoeff;

    public DistortionEffect() {
        updateToneCoeff();
    }

    @Override public TrimFilter getTrimFilter() { return trim; }
    @Override public void setSampleRate(double sampleRate) { trim.setSampleRate(sampleRate); }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;

        double driveGain = 1.0 + (drive / 100.0) * 19.0; // 1x to 20x
        double outLevel = level / 100.0;
        double tc = toneCoeff;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];
            double x = dry * driveGain;

            // Distortion
            double y = switch (mode) {
                case 0 -> softClip(x);
                case 1 -> hardClip(x);
                case 2 -> waveFold(x);
                case 3 -> tubeClip(x);
                case 4 -> fuzzClip(x);
                default -> hardClip(x);
            };

            // Tone (one-pole lowpass)
            toneLpState += tc * (y - toneLpState);
            y = toneLpState;

            float wet = trim.processSample((float) (y * outLevel));
            samples[i] = dryF * dry + wetF * wet;
        }
    }

    private static double softClip(double x) { return Math.tanh(x); }

    private static double hardClip(double x) {
        return Math.max(-1.0, Math.min(1.0, x));
    }

    private static double waveFold(double x) {
        double ax = Math.abs(x);
        if (ax <= 1.0) return x;
        double rem = ax % 2.0;
        double sign = Math.signum(x);
        return sign * (rem <= 1.0 ? rem : 2.0 - rem);
    }

    private static double tubeClip(double x) {
        if (x >= 0) return Math.tanh(x * 0.8) * 1.2;
        else return Math.tanh(x * 1.2) * 0.8;
    }

    private static double fuzzClip(double x) {
        double threshold = 0.15;
        if (x > threshold) return 1.0;
        if (x < -threshold) return -1.0;
        return x / threshold;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "drive" -> { this.drive = Math.max(0, Math.min(100, value)); }
            case "tone" -> { this.tone = Math.max(0, Math.min(100, value)); updateToneCoeff(); }
            case "level" -> { this.level = Math.max(0, Math.min(100, value)); }
            case "mode" -> { this.mode = (int) Math.max(0, Math.min(4, value)); }
            case "mix" -> setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "drive" -> drive;
            case "tone" -> tone;
            case "level" -> level;
            case "mode" -> mode;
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
        m.put("drive", drive);
        m.put("tone", tone);
        m.put("level", level);
        m.put("mode", (double) mode);
        m.put("mix", mix);
        return m;
    }

    private void updateToneCoeff() {
        double fc = 200.0 * Math.pow(60.0, tone / 100.0);
        double rc = 1.0 / (2.0 * Math.PI * fc);
        double dt = 1.0 / 44100.0;
        this.toneCoeff = dt / (rc + dt);
    }
}
