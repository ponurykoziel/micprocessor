package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Simple gain stage. Multiplies every sample by a linear gain factor.
 */
public class GainEffect implements AudioEffect {

    private double gainDb = 0.0;  // -24 to +24
    private double gainLinear = 1.0;
    private boolean bypass;

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;
        float g = (float) gainLinear;
        for (int i = 0; i < count; i++) {
            samples[i] *= g;
        }
    }

    @Override
    public void setParam(String key, double value) {
        if ("gainDb".equals(key)) {
            this.gainDb = Math.max(-24, Math.min(24, value));
            this.gainLinear = Math.pow(10.0, gainDb / 20.0);
        }
    }

    @Override
    public double getParam(String key) {
        if ("gainDb".equals(key)) return gainDb;
        return 0;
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
        m.put("gainDb", gainDb);
        return m;
    }
}
