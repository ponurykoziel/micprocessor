package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 8-band parametric EQ using biquad filters.
 * <p>
 * Fixed frequencies: 60, 200, 500, 1000, 2000, 4000, 8000, 12000 Hz.
 * Each band has gain (-18/+18 dB) and Q (0.1–10).
 * </p>
 */
public class EqEffect implements AudioEffect {

    private static final double[] FREQS = {60, 200, 500, 1000, 2000, 4000, 8000, 12000};

    private final Biquad[] filters = new Biquad[8];
    private final double[] gains = new double[8];
    private final double[] qs = new double[8];
    private boolean bypass;
    private double mix = 100;
    private final TrimFilter trim = new TrimFilter();
    private double sampleRate = 44100;

    public EqEffect() {
        for (int i = 0; i < 8; i++) {
            filters[i] = new Biquad();
            gains[i] = 0;
            qs[i] = 1.0;
        }
    }

    @Override public TrimFilter getTrimFilter() { return trim; }
    @Override
    public void setSampleRate(double sr) {
        this.sampleRate = sr;
        trim.setSampleRate(sr);
        for (int i = 0; i < 8; i++) designBand(i);
    }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];
            float wet = dry;
            for (int b = 0; b < 8; b++) {
                if (gains[b] == 0) continue;
                wet = (float) filters[b].process(wet);
            }
            samples[i] = dryF * dry + wetF * trim.processSample(wet);
        }
    }

    @Override
    public void setParam(String key, double value) {
        if (key.startsWith("gain-")) {
            int freq = Integer.parseInt(key.substring(5));
            int idx = freqIndex(freq);
            if (idx >= 0) { gains[idx] = Math.max(-18, Math.min(18, value)); designBand(idx); }
        } else if (key.startsWith("q-")) {
            int freq = Integer.parseInt(key.substring(2));
            int idx = freqIndex(freq);
            if (idx >= 0) { qs[idx] = Math.max(0.1, Math.min(10, value)); designBand(idx); }
        } else if ("mix".equals(key)) {
            setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        if (key.startsWith("gain-")) {
            int idx = freqIndex(Integer.parseInt(key.substring(5)));
            return idx >= 0 ? gains[idx] : 0;
        } else if (key.startsWith("q-")) {
            int idx = freqIndex(Integer.parseInt(key.substring(2)));
            return idx >= 0 ? qs[idx] : 1.0;
        } else if ("mix".equals(key)) {
            return mix;
        }
        return 0;
    }

    @Override public void setBypass(boolean bypass) { this.bypass = bypass; }
    @Override public boolean isBypassed() { return bypass; }
    @Override public void setMix(double mix) { this.mix = Math.max(0, Math.min(100, mix)); }
    @Override public double getMix() { return mix; }

    @Override
    public Map<String, Double> getParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        for (int i = 0; i < 8; i++) {
            m.put("gain-" + (int) FREQS[i], gains[i]);
            m.put("q-" + (int) FREQS[i], qs[i]);
        }
        m.put("mix", mix);
        return m;
    }

    private int freqIndex(int freq) {
        for (int i = 0; i < FREQS.length; i++) {
            if ((int) FREQS[i] == freq) return i;
        }
        return -1;
    }

    private void designBand(int idx) {
        double freq = FREQS[idx];
        double gain = gains[idx];
        double q = qs[idx];
        filters[idx].designPeak(sampleRate, freq, q, gain);
    }

    private static class Biquad {
        private double a0, a1, a2, b0, b1, b2;
        private double x1, x2, y1, y2;

        void designPeak(double fs, double f0, double Q, double dBgain) {
            double A = Math.pow(10.0, dBgain / 40.0);
            double w0 = 2.0 * Math.PI * f0 / fs;
            double alpha = Math.sin(w0) / (2.0 * Q);

            b0 = 1.0 + alpha * A;
            b1 = -2.0 * Math.cos(w0);
            b2 = 1.0 - alpha * A;
            a0 = 1.0 + alpha / A;
            a1 = -2.0 * Math.cos(w0);
            a2 = 1.0 - alpha / A;

            double invA0 = 1.0 / a0;
            b0 *= invA0; b1 *= invA0; b2 *= invA0;
            a1 *= invA0; a2 *= invA0;
        }

        double process(double x) {
            double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1; x1 = x;
            y2 = y1; y1 = y;
            return y;
        }
    }
}
