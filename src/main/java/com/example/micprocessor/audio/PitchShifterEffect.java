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

            // ── Crossfade: triangular window ──
            double fade;
            if (gc < cfs) {
                fade = gc / (double) cfs;            // fade in B
            } else if (gc > gs - cfs) {
                fade = (gs - gc) / (double) cfs;     // fade out B
            } else {
                fade = 1.0;                           // full B
            }
            if (fade < 0) fade = 0;
            if (fade > 1) fade = 1;

            double wet = sampA * (1.0 - fade) + sampB * fade;

            // ── Advance read pointers at pitch-shifted rate ──
            rpA += ratio;
            rpB += ratio;
            gc++;

            // ── Grain boundary ──
            if (gc >= gs) {
                gc = 0;
                rpA = rpB;
                rpB = rpA + gs / 2.0;
            }

            // ── Keep read pointers in valid range vs write head ──
            double distA = wp - rpA;
            if (distA < 0) distA += size;
            double distB = wp - rpB;
            if (distB < 0) distB += size;

            double minDist = cfs + 2;
            double maxDist = size - gs - 2;

            if (distA < minDist) { rpA -= gs; if (rpA < 0) rpA += size; }
            if (distB < minDist) { rpB -= gs; if (rpB < 0) rpB += size; }
            if (distA > maxDist) { rpA += gs; if (rpA >= size) rpA -= size; }
            if (distB > maxDist) { rpB += gs; if (rpB >= size) rpB -= size; }

            samples[i] = dryF * dry + wetF * (float) wet;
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

        // If grain size changed mid-stream, realign read pointers
        // to avoid misaligned grain boundaries and glitches.
        if (buffer != null && grainSize != oldGs) {
            realignReadPointers();
        }
    }

    private void allocBuffer() {
        // ~250ms buffer for safe read-ahead/behind
        this.bufferSize = (int) (sampleRate * 0.25);
        this.buffer = new double[bufferSize];

        // Place write head far enough ahead that read pointers
        // start at a safe distance — avoids the correction logic
        // jumping them backward into the uninitialized (zero) region.
        int safeMargin = grainSize + crossfadeSize + 2;
        this.writePos = safeMargin % bufferSize;

        this.readPosA = 0;
        this.readPosB = grainSize / 2.0;
        this.grainCounter = 0;
    }

    /**
     * Reset grain state so read pointers are safely behind the current
     * write head. Called when grain size changes mid-stream.
     */
    private void realignReadPointers() {
        int size = bufferSize;
        int gs = grainSize;
        int cfs = crossfadeSize;
        int safeMargin = gs + cfs + 2;

        // Position read pointers safely behind the write head
        this.readPosA = (writePos - safeMargin + size) % size;
        this.readPosB = (readPosA + gs / 2.0) % size;
        this.grainCounter = 0;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
