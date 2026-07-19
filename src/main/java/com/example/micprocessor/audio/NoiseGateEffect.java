package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Noise gate with envelope follower.
 * <p>
 * When the input level is below the threshold, the signal is attenuated
 * by the reduction amount. When above, it passes through. Attack and
 * release control how fast the gate opens and closes.
 * </p>
 * <p>
 * Params: threshold (-80–0 dB), reduction (0–60 dB),
 *         attack (0.1–50 ms), release (10–1000 ms), hold (0–500 ms).
 * </p>
 */
public class NoiseGateEffect implements AudioEffect {

    private double thresholdDb = -40;
    private double reductionDb = 30;
    private double attackMs = 1;
    private double releaseMs = 100;
    private double holdMs = 10;

    private boolean bypass;
    private double mix = 100;
    private final TrimFilter trim = new TrimFilter();

    private double env;
    private double attackCoeff;
    private double releaseCoeff;
    private double thresholdLinear;
    private double reductionLinear;
    private int holdSamples;
    private int holdCounter;

    private double sampleRate = 44100;

    public NoiseGateEffect() { recalc(); }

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
        double redLin = reductionLinear;
        double e = env;
        int hold = holdSamples;
        int hc = holdCounter;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];
            double abs = Math.abs(dry);

            // Envelope follower
            double target = abs > 1e-10 ? abs : 0;
            if (target > e) e += atk * (target - e);
            else e += rel * (target - e);

            // Gate decision with hold
            double gain;
            if (e > thresh) {
                gain = 1.0;
                hc = hold;
            } else if (hc > 0) {
                gain = 1.0;
                hc--;
            } else {
                gain = redLin;
            }

            float wet = trim.processSample((float) (dry * gain));
            samples[i] = dryF * dry + wetF * wet;
        }

        env = e;
        holdCounter = hc;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "threshold" -> { this.thresholdDb = Math.max(-80, Math.min(0, value)); recalc(); }
            case "reduction" -> { this.reductionDb = Math.max(0, Math.min(60, value)); recalc(); }
            case "attack" -> { this.attackMs = Math.max(0.1, Math.min(50, value)); recalc(); }
            case "release" -> { this.releaseMs = Math.max(10, Math.min(1000, value)); recalc(); }
            case "hold" -> { this.holdMs = Math.max(0, Math.min(500, value)); recalc(); }
            case "mix" -> setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "threshold" -> thresholdDb;
            case "reduction" -> reductionDb;
            case "attack" -> attackMs;
            case "release" -> releaseMs;
            case "hold" -> holdMs;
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
        m.put("reduction", reductionDb);
        m.put("attack", attackMs);
        m.put("release", releaseMs);
        m.put("hold", holdMs);
        m.put("mix", mix);
        return m;
    }

    private void recalc() {
        double sr = sampleRate;
        this.attackCoeff = 1.0 - Math.exp(-1.0 / (attackMs / 1000.0 * sr));
        this.releaseCoeff = 1.0 - Math.exp(-1.0 / (releaseMs / 1000.0 * sr));
        this.thresholdLinear = Math.pow(10.0, thresholdDb / 20.0);
        this.reductionLinear = Math.pow(10.0, -reductionDb / 20.0);
        this.holdSamples = (int) (holdMs / 1000.0 * sr);
        this.holdCounter = 0;
    }
}
