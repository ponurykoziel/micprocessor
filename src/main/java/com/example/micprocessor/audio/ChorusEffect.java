package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Chorus effect using multiple modulated delay lines.
 * <p>
 * Params: rate (0.1–5 Hz), depth (0–100%), delay (1–20 ms),
 *         feedback (0–50%), voices (1–20), spread (0–100%).
 * </p>
 */
public class ChorusEffect implements AudioEffect {

    private double rate = 0.8;       // Hz
    private double depth = 60;       // 0–100%
    private double delayMs = 8;      // 1–20 ms
    private double feedback = 20;    // 0–90%
    private int voices = 2;          // 1–20
    private double spread = 50;      // 0–100%, maps to pow 0.2–5.0

    private boolean bypass;
    private double mix = 50;
    private final TrimFilter trim = new TrimFilter();

    private double[] buffer;
    private int bufferSize;
    private int writePos;
    private double[] lfoPhases;
    private double sampleRate = 44100;

    public ChorusEffect() { allocBuffer(); }

    @Override public TrimFilter getTrimFilter() { return trim; }
    @Override
    public void setSampleRate(double sampleRate) {
        this.sampleRate = sampleRate;
        trim.setSampleRate(sampleRate);
        allocBuffer();
    }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;

        double sr = sampleRate;
        double lfoFreq = rate;
        double depthSamples = depth / 100.0 * delayMs / 1000.0 * sr * 0.5;
        double baseDelay = delayMs / 1000.0 * sr;
        double fb = feedback / 100.0;
        int n = voices;
        int size = bufferSize;
        int wp = writePos;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];

            double wetSum = 0;
            for (int v = 0; v < n; v++) {
                lfoPhases[v] += 2.0 * Math.PI * lfoFreq / sr;
                if (lfoPhases[v] > 2.0 * Math.PI) lfoPhases[v] -= 2.0 * Math.PI;

                double mod = Math.sin(lfoPhases[v]) * depthSamples;
                double delaySamps = baseDelay + mod;
                if (delaySamps < 1) delaySamps = 1;
                if (delaySamps >= size) delaySamps = size - 1;

                double frac = delaySamps - Math.floor(delaySamps);
                int rp = (wp - (int) delaySamps + size) % size;
                int rpNext = (rp + 1) % size;

                double delayed = buffer[rp] * (1.0 - frac) + buffer[rpNext] * frac;
                wetSum += delayed;
            }

            double wet = wetSum / n;
            buffer[wp] = dry + fb * wet;
            wp = (wp + 1) % size;

            samples[i] = dryF * dry + wetF * trim.processSample((float) wet);
        }

        writePos = wp;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "rate" -> this.rate = Math.max(0.1, Math.min(5, value));
            case "depth" -> this.depth = Math.max(0, Math.min(100, value));
            case "delay" -> this.delayMs = Math.max(1, Math.min(20, value));
            case "feedback" -> this.feedback = Math.max(0, Math.min(90, value));
            case "voices" -> {
                int v = (int) value;
                if (v < 1) v = 1;
                if (v > 20) v = 20;
                if (v != this.voices) { this.voices = v; allocVoices(); }
            }
            case "spread" -> {
                this.spread = Math.max(0, Math.min(100, value));
                allocVoices();
            }
            case "mix" -> setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "rate" -> rate;
            case "depth" -> depth;
            case "delay" -> delayMs;
            case "feedback" -> feedback;
            case "voices" -> voices;
            case "spread" -> spread;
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
        m.put("delay", delayMs);
        m.put("feedback", feedback);
        m.put("voices", (double) voices);
        m.put("spread", spread);
        m.put("mix", mix);
        return m;
    }

    private void allocBuffer() {
        this.bufferSize = (int) (sampleRate * 0.05); // 50ms max
        this.buffer = new double[bufferSize];
        this.writePos = 0;
        allocVoices();
    }

    private void allocVoices() {
        this.lfoPhases = new double[voices];
        // Map spread 0–100 → pow 0.2–5.0
        double pow = 0.2 + (spread / 100.0) * (5.0 - 0.2);
        for (int v = 0; v < voices; v++) {
            double t = (voices == 1) ? 0.0 : (double) v / (voices - 1);
            double curved = Math.pow(t, pow);
            lfoPhases[v] = curved * 2.0 * Math.PI;
        }
    }
}
