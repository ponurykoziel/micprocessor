package com.example.micprocessor.audio;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Real-time pitch shifter using overlapping grains with crossfading.
 * <p>
 * Time-domain PSOLA-like approach: two read pointers advance through a
 * circular buffer at the pitch-shifted rate, crossfaded at grain boundaries.
 * Suitable for live microphone processing (±1 octave).
 * </p>
 * <p>
 * Params: semitones (-12..+12), cents (-100..+100),
 *         windowMs (10–80 ms), overlap (10–90%).
 * </p>
 */
public class PitchShifterEffect implements AudioEffect {

    private double semitones = 0;     // -12 to +12
    private double cents = 0;         // -100 to +100
    private double windowMs = 30;     // 10–80 ms
    private double overlap = 50;      // 10–90%

    private boolean bypass;
    private double mix = 100;
    private final TrimFilter trim = new TrimFilter();

    // DSP state
    private double[] buffer;
    private int bufferSize;
    private int writePos;
    private double readPosA;
    private double readPosB;
    private int grainCounter;
    private int grainSize;
    private int crossfadeSize;
    private double pitchRatio;
    private double sampleRate = 44100;

    @Override public TrimFilter getTrimFilter() { return trim; }
    @Override public void setSampleRate(double sampleRate) { trim.setSampleRate(sampleRate); }

    public PitchShifterEffect() {
        recalc();
        allocBuffer();
    }

    @Override
    public void process(float[] samples, int count) {
        if (bypass) return;

        double ratio = pitchRatio;
        int gs = grainSize;
        int cfs = crossfadeSize;
        int size = bufferSize;
        int wp = writePos;
        double rpA = readPosA;
        double rpB = readPosB;
        int gc = grainCounter;
        float wetF = (float) (mix / 100.0);
        float dryF = 1.0f - wetF;

        for (int i = 0; i < count; i++) {
            float dry = samples[i];

            // Write to circular buffer
            buffer[wp] = dry;
            wp = (wp + 1) % size;

            // ── Read grain A (linear interpolation) ──
            int ia = (int) rpA;
            double fracA = rpA - ia;
            int ia1 = (ia + size) % size;
            int ia2 = (ia + 1 + size) % size;
            double sampA = buffer[ia1] * (1.0 - fracA) + buffer[ia2] * fracA;

            // ── Read grain B ──
            int ib = (int) rpB;
            double fracB = rpB - ib;
            int ib1 = (ib + size) % size;
            int ib2 = (ib + 1 + size) % size;
            double sampB = buffer[ib1] * (1.0 - fracB) + buffer[ib2] * fracB;

            // ── Crossfade: A fades out (1→0), B fades in (0→1) ──
            // At gc=0: A=1, B=0. At gc=gs-1: A=0, B=1.
            double windowA, windowB;
            if (gc < cfs) {
                // A=1, B ramps 0→1
                windowA = 1.0;
                windowB = gc / (double) cfs;
            } else if (gc >= gs - cfs) {
                // A ramps 1→0, B=1
                windowA = (gs - gc) / (double) cfs;
                windowB = 1.0;
            } else {
                windowA = 1.0;
                windowB = 1.0;
            }
            if (windowA < 0) windowA = 0;
            if (windowB < 0) windowB = 0;
            if (windowA > 1) windowA = 1;
            if (windowB > 1) windowB = 1;

            double wet = sampA * windowA + sampB * windowB;

            // ── Advance read pointers at pitch-shifted rate ──
            rpA += ratio;
            rpB += ratio;
            gc++;

            // ── Grain boundary ──
            if (gc >= gs) {
                gc = 0;
                // Reposition both pointers relative to write head.
                // At this moment windowA≈0 (A is silent), windowB≈1 (B is full).
                // So we can jump A anywhere — it's inaudible.
                // B becomes the new "A" (continuous), and the old A (reset)
                // becomes the new "B".
                double safeDist = gs + cfs + 4;
                double newBase = wp - safeDist;
                if (newBase < 0) newBase += size;
                rpA = newBase;           // new A (was old B's role, but we reset both)
                rpB = (newBase + gs / 2.0) % size;  // new B, half a grain ahead
            }

            samples[i] = dryF * dry + wetF * trim.processSample((float) wet);
        }

        writePos = wp;
        readPosA = rpA;
        readPosB = rpB;
        grainCounter = gc;
    }

    @Override
    public void setParam(String key, double value) {
        switch (key) {
            case "semitones" -> { this.semitones = clamp(value, -12, 12); recalc(); }
            case "cents"     -> { this.cents = clamp(value, -100, 100); recalc(); }
            case "windowMs"  -> { this.windowMs = clamp(value, 10, 80); recalc(); }
            case "overlap"   -> { this.overlap = clamp(value, 10, 90); recalc(); }
            case "mix"       -> setMix(value);
        }
    }

    @Override
    public double getParam(String key) {
        return switch (key) {
            case "semitones" -> semitones;
            case "cents"     -> cents;
            case "windowMs"  -> windowMs;
            case "overlap"   -> overlap;
            case "mix"       -> mix;
            default -> 0;
        };
    }

    @Override public void setBypass(boolean bypass) { this.bypass = bypass; }
    @Override public boolean isBypassed() { return bypass; }
    @Override public void setMix(double mix) { this.mix = clamp(mix, 0, 100); }
    @Override public double getMix() { return mix; }

    @Override
    public Map<String, Double> getParams() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("semitones", semitones);
        m.put("cents", cents);
        m.put("windowMs", windowMs);
        m.put("overlap", overlap);
        m.put("mix", mix);
        return m;
    }

    private void recalc() {
        double totalSemitones = semitones + cents / 100.0;
        this.pitchRatio = Math.pow(2.0, totalSemitones / 12.0);

        int oldGs = this.grainSize;
        this.grainSize = (int) (windowMs / 1000.0 * sampleRate);
        if (grainSize < 16) grainSize = 16;
        this.crossfadeSize = (int) (grainSize * overlap / 100.0);
        if (crossfadeSize < 2) crossfadeSize = 2;
        if (crossfadeSize > grainSize / 2) crossfadeSize = grainSize / 2;

        if (buffer != null && grainSize != oldGs) {
            realignReadPointers();
        }
    }

    private void allocBuffer() {
        // ~1 second buffer for plenty of headroom
        this.bufferSize = (int) (sampleRate * 1.0);
        this.buffer = new double[bufferSize];

        int safeMargin = grainSize + crossfadeSize + 4;
        this.writePos = safeMargin % bufferSize;
        this.readPosA = 0;
        this.readPosB = grainSize / 2.0;
        this.grainCounter = 0;
    }

    private void realignReadPointers() {
        int size = bufferSize;
        int gs = grainSize;
        int cfs = crossfadeSize;
        int safeMargin = gs + cfs + 4;

        this.readPosA = (writePos - safeMargin + size) % size;
        this.readPosB = (readPosA + gs / 2.0) % size;
        this.grainCounter = 0;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
