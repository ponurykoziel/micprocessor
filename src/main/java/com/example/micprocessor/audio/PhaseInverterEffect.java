package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Phase Inverter — multiplies every sample by -1.
 * No params except bypass and mix. Useful for fixing phase issues in a chain.
 */
public class PhaseInverterEffect implements AudioEffect {

    private boolean bypass;
    private double mix = 100;
    private final TrimFilter trim = new TrimFilter();

    @Override public TrimFilter getTrimFilter() { return trim; }

    @Override
    public void setSampleRate(double sampleRate) { trim.setSampleRate(sampleRate); }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];
            float wet = trim.processSample(-dry);
            samples[i] = dryF * dry + wetF * wet;
        }
    }

    @Override
    public void setParam(String key, double value) {
        if ("mix".equals(key)) setMix(value);
    }

    @Override
    public double getParam(String key) {
        if ("mix".equals(key)) return mix;
        return 0;
    }

    @Override public void setBypass(boolean bypass) { this.bypass = bypass; }
    @Override public boolean isBypassed() { return bypass; }
    @Override public void setMix(double mix) { this.mix = Math.max(0, Math.min(100, mix)); }
    @Override public double getMix() { return mix; }

    @Override
    public Map<String, Double> getParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("mix", mix);
        return m;
    }
}
