package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Phaser effect using a chain of all-pass filters modulated by an LFO.
 * <p>
 * Params: rate (0.1–10 Hz), depth (0–100%), feedback (0–90%), stages (2–12, even).
 * </p>
 */
public class PhaserEffect implements AudioEffect {

    private double rate = 0.5;        // Hz
    private double depth = 70;        // 0–100%
    private double feedback = 50;     // 0–90%
    private int stages = 4;           // 2,4,6,8,10,12

    private boolean bypass;
    private double mix = 100;
    private final TrimFilter trim = new TrimFilter();

    // All-pass state
    private double[] x1, x2, y1, y2;
    private double lfoPhase;
    private double prevOut;

    private double sampleRate = 44100;

    public PhaserEffect() {
        allocStages();
    }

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
        double lfoFreq = rate;
        double depthNorm = depth / 100.0;
        double fb = feedback / 100.0;
        int n = stages;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];

            // LFO: sine, 0.5–5 kHz range for all-pass center
            lfoPhase += 2.0 * Math.PI * lfoFreq / sr;
            if (lfoPhase > 2.0 * Math.PI) lfoPhase -= 2.0 * Math.PI;
            double lfo = Math.sin(lfoPhase) * depthNorm;
            double freq = 200.0 * Math.pow(25.0, lfo); // 200 Hz to 5000 Hz

            // Design coefficient for this sample
            double w0 = 2.0 * Math.PI * freq / sr;
            double alpha = Math.tan(w0 / 2.0);
            double a0 = (1.0 - alpha) / (1.0 + alpha);

            // Process through all-pass chain
            double x = dry + fb * prevOut;
            for (int s = 0; s < n; s++) {
                double y = a0 * x + x1[s] - a0 * y1[s];
                x1[s] = x;
                y1[s] = y;
                x = y;
            }
            prevOut = x;

            float wet = trim.processSample((float) x);
            samples[i] = dryF * dry + wetF * wet;
        }
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "rate" -> this.rate = Math.max(0.1, Math.min(10, value));
            case "depth" -> this.depth = Math.max(0, Math.min(100, value));
            case "feedback" -> this.feedback = Math.max(0, Math.min(90, value));
            case "stages" -> {
                int s = (int) value;
                if (s < 2) s = 2;
                if (s > 12) s = 12;
                if (s % 2 != 0) s++;
                if (s != this.stages) { this.stages = s; allocStages(); }
            }
            case "mix" -> setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "rate" -> rate;
            case "depth" -> depth;
            case "feedback" -> feedback;
            case "stages" -> stages;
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
        m.put("rate", rate);
        m.put("depth", depth);
        m.put("feedback", feedback);
        m.put("stages", (double) stages);
        m.put("mix", mix);
        return m;
    }

    private void allocStages() {
        this.x1 = new double[stages];
        this.x2 = new double[stages];
        this.y1 = new double[stages];
        this.y2 = new double[stages];
        this.lfoPhase = 0;
        this.prevOut = 0;
    }
}
