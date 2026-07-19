package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Simple Schroeder reverb with 4 comb filters and 2 all-pass filters.
 * <p>
 * Params: size (0–100%, room size), decay (0–100%, reverb tail length),
 *         damping (0–100%, high-frequency absorption), width (0–100%, stereo spread).
 * </p>
 * <p>
 * <b>size</b> scales the comb and all-pass delay lengths from 0.5× (size=0)
 * to 1.5× (size=100), with size=50 being the nominal 1.0×.
 * </p>
 * <p>
 * <b>width</b> is reserved for a future stereo pipeline. Currently the
 * pipeline is mono, so width has no audible effect.
 * </p>
 */
public class ReverbEffect implements AudioEffect {

    private double size = 50;       // 0–100%
    private double decay = 40;      // 0–100%
    private double damping = 50;    // 0–100%
    private double width = 100;     // 0–100% — reserved for stereo

    private boolean bypass;
    private double mix = 30;
    private final TrimFilter trim = new TrimFilter();

    // Base delay lengths in ms (prime-ish for diffusion)
    private static final double[] BASE_COMB_MS = {29.7, 37.1, 41.3, 43.7};
    private static final double[] BASE_AP_MS   = {5.0, 1.7};

    // Effective delay lengths in samples (recomputed when size changes)
    private int combLen1, combLen2, combLen3, combLen4;
    private int apLen1, apLen2;

    // Buffers — allocated at 1.5× the nominal (size=50) length
    private final double[] combBuf1, combBuf2, combBuf3, combBuf4;
    private final double[] apBuf1, apBuf2;
    private int combPos1, combPos2, combPos3, combPos4;
    private int apPos1, apPos2;

    // Damping lowpass state
    private double lpState;

    private double sampleRate = 44100;

    @Override public TrimFilter getTrimFilter() { return trim; }
    @Override public void setSampleRate(double sampleRate) { trim.setSampleRate(sampleRate); }

    public ReverbEffect() {
        // Allocate buffers at max size (1.5× nominal)
        int maxComb1 = msToSamples(BASE_COMB_MS[0] * 1.5);
        int maxComb2 = msToSamples(BASE_COMB_MS[1] * 1.5);
        int maxComb3 = msToSamples(BASE_COMB_MS[2] * 1.5);
        int maxComb4 = msToSamples(BASE_COMB_MS[3] * 1.5);
        int maxAp1   = msToSamples(BASE_AP_MS[0]   * 1.5);
        int maxAp2   = msToSamples(BASE_AP_MS[1]   * 1.5);

        combBuf1 = new double[maxComb1];
        combBuf2 = new double[maxComb2];
        combBuf3 = new double[maxComb3];
        combBuf4 = new double[maxComb4];
        apBuf1   = new double[maxAp1];
        apBuf2   = new double[maxAp2];

        recalcSize();
    }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;

        double dec = decay / 100.0 * 0.95;
        double damp = 1.0 - damping / 100.0 * 0.9; // 0.1 to 1.0
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        int cl1 = combLen1, cl2 = combLen2, cl3 = combLen3, cl4 = combLen4;
        int al1 = apLen1, al2 = apLen2;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];

            // Read comb outputs
            double c1 = combBuf1[combPos1];
            double c2 = combBuf2[combPos2];
            double c3 = combBuf3[combPos3];
            double c4 = combBuf4[combPos4];

            // Damping lowpass
            lpState += damp * ((c1 + c2 + c3 + c4) * 0.25 - lpState);

            // Write back with feedback
            double input = dry + lpState * dec;
            combBuf1[combPos1] = input;
            combBuf2[combPos2] = input;
            combBuf3[combPos3] = input;
            combBuf4[combPos4] = input;

            combPos1 = (combPos1 + 1) % cl1;
            combPos2 = (combPos2 + 1) % cl2;
            combPos3 = (combPos3 + 1) % cl3;
            combPos4 = (combPos4 + 1) % cl4;

            // All-pass diffusion
            double apIn = (c1 + c2 + c3 + c4) * 0.25;
            double ap1 = apBuf1[apPos1];
            double ap1Out = apIn * 0.7 + ap1;
            apBuf1[apPos1] = apIn - ap1Out * 0.7;
            apPos1 = (apPos1 + 1) % al1;

            double ap2 = apBuf2[apPos2];
            double ap2Out = ap1Out * 0.7 + ap2;
            apBuf2[apPos2] = ap1Out - ap2Out * 0.7;
            apPos2 = (apPos2 + 1) % al2;

            float wet = trim.processSample((float) ap2Out);
            samples[i] = dryF * dry + wetF * wet;
        }
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "size" -> {
                this.size = Math.max(0, Math.min(100, value));
                recalcSize();
            }
            case "decay" -> this.decay = Math.max(0, Math.min(100, value));
            case "damping" -> this.damping = Math.max(0, Math.min(100, value));
            case "width" -> this.width = Math.max(0, Math.min(100, value));
            case "mix" -> setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "size" -> size;
            case "decay" -> decay;
            case "damping" -> damping;
            case "width" -> width;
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
        m.put("size", size);
        m.put("decay", decay);
        m.put("damping", damping);
        m.put("width", width);
        m.put("mix", mix);
        return m;
    }

    private void recalcSize() {
        // Map size 0→100 to scale 0.5→1.5
        double scale = 0.5 + (size / 100.0);

        combLen1 = msToSamples(BASE_COMB_MS[0] * scale);
        combLen2 = msToSamples(BASE_COMB_MS[1] * scale);
        combLen3 = msToSamples(BASE_COMB_MS[2] * scale);
        combLen4 = msToSamples(BASE_COMB_MS[3] * scale);
        apLen1   = msToSamples(BASE_AP_MS[0]   * scale);
        apLen2   = msToSamples(BASE_AP_MS[1]   * scale);

        // Clamp positions in case they now exceed the new lengths
        if (combPos1 >= combLen1) combPos1 = 0;
        if (combPos2 >= combLen2) combPos2 = 0;
        if (combPos3 >= combLen3) combPos3 = 0;
        if (combPos4 >= combLen4) combPos4 = 0;
        if (apPos1   >= apLen1)   apPos1   = 0;
        if (apPos2   >= apLen2)   apPos2   = 0;
    }

    private int msToSamples(double ms) {
        return Math.max(1, (int) (ms / 1000.0 * sampleRate));
    }
}
