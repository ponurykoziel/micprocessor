package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Octaver — generates sub and upper octaves from the input signal.
 * <p>
 * Octave-down uses a pre-filtered zero-crossing flip-flop → square wave → lowpass.
 * Octave-up uses full-wave rectification (abs) and squared rectification.
 * </p>
 * <p>
 * Params: octaveDown2 (0–100), octaveDown1 (0–100), octaveUp1 (0–100),
 *         octaveUp2 (0–100), dry (0–100).
 * </p>
 */
public class OctaverEffect implements AudioEffect {

    private double octaveDown2 = 0;   // -2 oct, 0–100%
    private double octaveDown1 = 0;   // -1 oct, 0–100%
    private double octaveUp1 = 0;     // +1 oct, 0–100%
    private double octaveUp2 = 0;     // +2 oct, 0–100%
    private double dry = 100;         // dry level 0–100%

    private boolean bypass;
    private double mix = 100;
    private final TrimFilter trim = new TrimFilter();

    // Pre-filter: lowpass ~300 Hz to clean up input before ZC detection
    private double preLpState;
    private double preLpCoeff;

    // Octave-down state
    private boolean flipFlop1;
    private boolean flipFlop2;
    private double prevIn1;          // previous pre-filtered input for ZC detect (od1)
    private double prevIn2;          // previous lp1 for ZC detect (od2)
    private double lp1, lp2;         // lowpass states for smoothing squares
    private double lpCoeff1;         // ~400 Hz for od1
    private double lpCoeff2;         // ~200 Hz for od2

    // Octave-up-2 state
    private double hpState;          // highpass state for DC removal
    private double hpCoeff;

    private double sampleRate = 44100;

    public OctaverEffect() {
        recalc();
    }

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

        double od2 = octaveDown2 / 100.0;
        double od1 = octaveDown1 / 100.0;
        double ou1 = octaveUp1 / 100.0;
        double ou2 = octaveUp2 / 100.0;
        double dryG = dry / 100.0;
        double preLpc = preLpCoeff;
        double lpc1 = lpCoeff1;
        double lpc2 = lpCoeff2;
        double hpc = hpCoeff;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        boolean ff1 = flipFlop1;
        boolean ff2 = flipFlop2;
        double pi1 = prevIn1;
        double pi2 = prevIn2;
        double l1 = lp1;
        double l2 = lp2;
        double preLp = preLpState;
        double hp = hpState;

        for (int i = 0; i < count; i++) {
            float drySample = samples[i];
            double x = drySample;

            // ── Pre-filter: lowpass ~300 Hz to remove harmonics ──
            preLp += preLpc * (x - preLp);
            double clean = preLp;

            // ── Octave down 1: zero-crossing on pre-filtered signal → flip-flop ──
            // Hysteresis: only trigger ZC when crossing exceeds a small threshold
            if ((clean >= 0.01 && pi1 < -0.01) || (clean <= -0.01 && pi1 > 0.01)) {
                ff1 = !ff1;
            }
            pi1 = clean;
            double sq1 = ff1 ? 1.0 : -1.0;
            l1 += lpc1 * (sq1 - l1);  // lowpass smooth ~400 Hz

            // ── Octave down 2: ZC on lp1 → flip-flop ──
            if ((l1 >= 0.01 && pi2 < -0.01) || (l1 <= -0.01 && pi2 > 0.01)) {
                ff2 = !ff2;
            }
            pi2 = l1;
            double sq2 = ff2 ? 1.0 : -1.0;
            l2 += lpc2 * (sq2 - l2);  // lowpass smooth ~200 Hz

            // ── Octave up 1: full-wave rectification ──
            double rect1 = Math.abs(x);

            // ── Octave up 2: square rect1, then HPF to remove DC ──
            double sq = rect1 * rect1;
            hp += hpc * (sq - hp);
            double rect2 = sq - hp;  // DC-blocked squared signal

            // ── Mix ──
            double wet = dryG * x
                       + od1 * l1
                       + od2 * l2
                       + ou1 * rect1
                       + ou2 * rect2;

            samples[i] = dryF * drySample + wetF * trim.processSample((float) wet);
        }

        flipFlop1 = ff1;
        flipFlop2 = ff2;
        prevIn1 = pi1;
        prevIn2 = pi2;
        lp1 = l1;
        lp2 = l2;
        preLpState = preLp;
        hpState = hp;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "octaveDown2" -> this.octaveDown2 = clamp(value);
            case "octaveDown1" -> this.octaveDown1 = clamp(value);
            case "octaveUp1"   -> this.octaveUp1 = clamp(value);
            case "octaveUp2"   -> this.octaveUp2 = clamp(value);
            case "dry"         -> this.dry = clamp(value);
            case "mix"         -> setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "octaveDown2" -> octaveDown2;
            case "octaveDown1" -> octaveDown1;
            case "octaveUp1"   -> octaveUp1;
            case "octaveUp2"   -> octaveUp2;
            case "dry"         -> dry;
            case "mix"         -> mix;
            default -> 0;
        };
    }

    @Override public void setBypass(boolean bypass) { this.bypass = bypass; }
    @Override public boolean isBypassed() { return bypass; }
    @Override public void setMix(double mix) { this.mix = clamp(mix); }
    @Override public double getMix() { return mix; }

    @Override
    public Map<String, Double> getParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("octaveDown2", octaveDown2);
        m.put("octaveDown1", octaveDown1);
        m.put("octaveUp1", octaveUp1);
        m.put("octaveUp2", octaveUp2);
        m.put("dry", dry);
        m.put("mix", mix);
        return m;
    }

    private void recalc() {
        double dt = 1.0 / sampleRate;

        // Pre-filter: lowpass ~300 Hz
        double preFc = 300;
        double preRc = 1.0 / (2.0 * Math.PI * preFc);
        this.preLpCoeff = dt / (preRc + dt);

        // Lowpass ~400 Hz for smoothing od1 square wave
        double fc1 = 400;
        double rc1 = 1.0 / (2.0 * Math.PI * fc1);
        this.lpCoeff1 = dt / (rc1 + dt);

        // Lowpass ~200 Hz for smoothing od2 square wave
        double fc2 = 200;
        double rc2 = 1.0 / (2.0 * Math.PI * fc2);
        this.lpCoeff2 = dt / (rc2 + dt);

        // Highpass ~40 Hz for DC blocking on octave-up-2
        double hpFc = 40;
        double hpRc = 1.0 / (2.0 * Math.PI * hpFc);
        this.hpCoeff = dt / (hpRc + dt);
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(100, v));
    }
}
