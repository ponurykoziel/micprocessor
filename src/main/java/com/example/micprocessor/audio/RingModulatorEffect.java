package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ring modulator — multiplies the signal by a carrier sine wave.
 * <p>
 * Params: frequency (20–4000 Hz), mix (0–100%).
 * </p>
 */
public class RingModulatorEffect implements AudioEffect {

    private double frequency = 200;   // 20–4000 Hz

    private boolean bypass;
    private double mix = 50;
    private final TrimFilter trim = new TrimFilter();

    private double phase;
    private double sampleRate = 44100;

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
        double freq = frequency;
        double ph = phase;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];

            ph += 2.0 * Math.PI * freq / sr;
            if (ph > 2.0 * Math.PI) ph -= 2.0 * Math.PI;

            float wet = trim.processSample(dry * (float) Math.sin(ph));
            samples[i] = dryF * dry + wetF * wet;
        }

        phase = ph;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "frequency" -> this.frequency = Math.max(20, Math.min(4000, value));
            case "mix" -> setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "frequency" -> frequency;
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
        m.put("frequency", frequency);
        m.put("mix", mix);
        return m;
    }
}
