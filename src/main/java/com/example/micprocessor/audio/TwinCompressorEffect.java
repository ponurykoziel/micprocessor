package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Twin Compressor — two compressors in one tile: "Soft" and "Hard".
 * <p>
 * Soft: ratio 1.0–3.0 (step 0.01), Hard: ratio 1–30 (step 1).
 * Wiring: soft→hard, hard→soft, or parallel.
 * Phase: same, invert soft, or invert hard.
 * </p>
 */
public class TwinCompressorEffect implements AudioEffect {

    // ── Soft compressor params ──
    private double softThresholdDb = -20;
    private double softRatio = 2.0;
    private double softAttackMs = 5;
    private double softReleaseMs = 100;
    private double softMakeupDb = 6;

    // ── Hard compressor params ──
    private double hardThresholdDb = -20;
    private double hardRatio = 4;
    private double hardAttackMs = 5;
    private double hardReleaseMs = 100;
    private double hardMakeupDb = 6;

    // ── Routing ──
    private int wiring = 0;   // 0=soft→hard, 1=hard→soft, 2=parallel
    private int phase = 0;    // 0=same, 1=invert soft, 2=invert hard

    private boolean bypass;
    private double mix = 100;
    private final TrimFilter trim = new TrimFilter();

    // ── Internal state ──
    private double softEnv;
    private double softAttackCoeff;
    private double softReleaseCoeff;
    private double softMakeupLinear;
    private double softThresholdLinear;

    private double hardEnv;
    private double hardAttackCoeff;
    private double hardReleaseCoeff;
    private double hardMakeupLinear;
    private double hardThresholdLinear;

    private double sampleRate = 44100;

    public TwinCompressorEffect() { recalc(); }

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

        double sAtk = softAttackCoeff, sRel = softReleaseCoeff;
        double sThresh = softThresholdLinear, sSlope = 1.0 - (1.0 / softRatio);
        double sMkup = softMakeupLinear, sE = softEnv;

        double hAtk = hardAttackCoeff, hRel = hardReleaseCoeff;
        double hThresh = hardThresholdLinear, hSlope = 1.0 - (1.0 / hardRatio);
        double hMkup = hardMakeupLinear, hE = hardEnv;

        int w = wiring, ph = phase;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];

            double softOut, hardOut;

            if (w == 2) {
                // ── Parallel: both process input independently ──
                softOut = compressSample(dry, sThresh, sSlope, sMkup, sAtk, sRel, true);
                hardOut = compressSample(dry, hThresh, hSlope, hMkup, hAtk, hRel, false);
                // Sum at 50% each
                double wet = 0.5 * softOut + 0.5 * hardOut;
                samples[i] = dryF * dry + wetF * trim.processSample((float) wet);
            } else if (w == 0) {
                // ── soft→hard ──
                softOut = compressSample(dry, sThresh, sSlope, sMkup, sAtk, sRel, true);
                if (ph == 1) softOut = -softOut;
                hardOut = compressSample((float) softOut, hThresh, hSlope, hMkup, hAtk, hRel, false);
                if (ph == 2) hardOut = -hardOut;
                samples[i] = dryF * dry + wetF * trim.processSample((float) hardOut);
            } else {
                // ── hard→soft ──
                hardOut = compressSample(dry, hThresh, hSlope, hMkup, hAtk, hRel, false);
                if (ph == 2) hardOut = -hardOut;
                softOut = compressSample((float) hardOut, sThresh, sSlope, sMkup, sAtk, sRel, true);
                if (ph == 1) softOut = -softOut;
                samples[i] = dryF * dry + wetF * trim.processSample((float) softOut);
            }
        }

        // Read back the env states from the last call
        // (they were updated in compressSample via the useSoft flag)
    }

    /**
     * Run one sample through a compressor stage.
     * @param useSoft if true, updates softEnv; otherwise hardEnv.
     */
    private double compressSample(float input, double thresh, double slope, double mkup,
                                  double atk, double rel, boolean useSoft) {
        double abs = Math.abs(input);
        double e = useSoft ? softEnv : hardEnv;

        double target = abs > 1e-10 ? abs : 0;
        if (target > e) e += atk * (target - e);
        else e += rel * (target - e);

        if (useSoft) softEnv = e; else hardEnv = e;

        double gain = 1.0;
        if (e > thresh) {
            double dbAbove = 20.0 * Math.log10(e / thresh);
            double grDb = dbAbove * slope;
            gain = Math.pow(10.0, -grDb / 20.0);
        }

        return input * gain * mkup;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "softThreshold" -> { this.softThresholdDb = Math.max(-50, Math.min(0, value)); recalc(); }
            case "softRatio" -> { this.softRatio = Math.max(1.0, Math.min(3.0, value)); recalc(); }
            case "softAttack" -> { this.softAttackMs = Math.max(0.1, Math.min(50, value)); recalc(); }
            case "softRelease" -> { this.softReleaseMs = Math.max(10, Math.min(1000, value)); recalc(); }
            case "softMakeup" -> { this.softMakeupDb = Math.max(0, Math.min(24, value)); recalc(); }
            case "hardThreshold" -> { this.hardThresholdDb = Math.max(-50, Math.min(0, value)); recalc(); }
            case "hardRatio" -> { this.hardRatio = Math.max(1, Math.min(30, value)); recalc(); }
            case "hardAttack" -> { this.hardAttackMs = Math.max(0.1, Math.min(50, value)); recalc(); }
            case "hardRelease" -> { this.hardReleaseMs = Math.max(10, Math.min(1000, value)); recalc(); }
            case "hardMakeup" -> { this.hardMakeupDb = Math.max(0, Math.min(24, value)); recalc(); }
            case "wiring" -> { this.wiring = (int) Math.max(0, Math.min(2, value)); }
            case "phase" -> { this.phase = (int) Math.max(0, Math.min(2, value)); }
            case "mix" -> setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "softThreshold" -> softThresholdDb;
            case "softRatio" -> softRatio;
            case "softAttack" -> softAttackMs;
            case "softRelease" -> softReleaseMs;
            case "softMakeup" -> softMakeupDb;
            case "hardThreshold" -> hardThresholdDb;
            case "hardRatio" -> hardRatio;
            case "hardAttack" -> hardAttackMs;
            case "hardRelease" -> hardReleaseMs;
            case "hardMakeup" -> hardMakeupDb;
            case "wiring" -> wiring;
            case "phase" -> phase;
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
        m.put("softThreshold", softThresholdDb);
        m.put("softRatio", softRatio);
        m.put("softAttack", softAttackMs);
        m.put("softRelease", softReleaseMs);
        m.put("softMakeup", softMakeupDb);
        m.put("hardThreshold", hardThresholdDb);
        m.put("hardRatio", hardRatio);
        m.put("hardAttack", hardAttackMs);
        m.put("hardRelease", hardReleaseMs);
        m.put("hardMakeup", hardMakeupDb);
        m.put("wiring", (double) wiring);
        m.put("phase", (double) phase);
        m.put("mix", mix);
        return m;
    }

    private void recalc() {
        double sr = sampleRate;
        this.softAttackCoeff = 1.0 - Math.exp(-1.0 / (softAttackMs / 1000.0 * sr));
        this.softReleaseCoeff = 1.0 - Math.exp(-1.0 / (softReleaseMs / 1000.0 * sr));
        this.softThresholdLinear = Math.pow(10.0, softThresholdDb / 20.0);
        this.softMakeupLinear = Math.pow(10.0, softMakeupDb / 20.0);

        this.hardAttackCoeff = 1.0 - Math.exp(-1.0 / (hardAttackMs / 1000.0 * sr));
        this.hardReleaseCoeff = 1.0 - Math.exp(-1.0 / (hardReleaseMs / 1000.0 * sr));
        this.hardThresholdLinear = Math.pow(10.0, hardThresholdDb / 20.0);
        this.hardMakeupLinear = Math.pow(10.0, hardMakeupDb / 20.0);
    }
}
