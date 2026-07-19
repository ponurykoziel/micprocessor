package com.example.micprocessor.audio;

/**
 * Lightweight audio meter that accumulates peak, RMS, and LUFS over a window.
 * <p>
 * Designed to be potato-safe: all math is simple float/double ops with no
 * allocations in the hot path. The caller calls {@link #feed(float[], int)}
 * with each buffer from the audio thread.
 * </p>
 * <p>
 * <b>Peak</b> is max-hold within the current window. <b>RMS</b> and
 * <b>LUFS</b> are computed over the same window. Call {@link #snapshot()}
 * periodically (every ~500ms) to latch the current readings and reset the
 * window for the next period.
 * </p>
 * <p>
 * The {@link #getPeakDb()}, {@link #getRmsDb()}, etc. accessors return the
 * <i>last latched</i> values — safe to call from any thread.
 * </p>
 */
public class MeterEngine {

    // Live accumulators (audio thread only, via feed)
    private float peakAbs = 0f;
    private double sumSq = 0.0;
    private int sampleCount = 0;
    private boolean clipping = false;

    // Latched values (published by snapshot, read by status endpoint)
    private volatile double latchedPeakDb = Double.NEGATIVE_INFINITY;
    private volatile double latchedRmsDb = Double.NEGATIVE_INFINITY;
    private volatile double latchedLufs = Double.NEGATIVE_INFINITY;
    private volatile boolean latchedClipping = false;

    // ── Feed (audio thread) ─────────────────────────────────────────

    /**
     * Feed a buffer of samples into the meter.
     * Called from the audio processing thread only.
     */
    public void feed(float[] samples, int count) {
        for (int i = 0; i < count; i++) {
            float abs = Math.abs(samples[i]);
            if (abs > peakAbs) peakAbs = abs;
            if (abs > 1.0f) clipping = true;
            sumSq += (double) samples[i] * samples[i];
        }
        sampleCount += count;
    }

    // ── Snapshot (called periodically, e.g. every ~500ms) ───────────

    /**
     * Compute readings from the current window, latch them for the status
     * endpoint, and reset the accumulators for the next window.
     * <p>
     * Called from the audio thread. Synchronized so it's also safe from
     * a timer thread if needed.
     * </p>
     */
    public synchronized void snapshot() {
        if (sampleCount == 0) {
            latchedPeakDb = Double.NEGATIVE_INFINITY;
            latchedRmsDb = Double.NEGATIVE_INFINITY;
            latchedLufs = Double.NEGATIVE_INFINITY;
            latchedClipping = false;
        } else {
            latchedPeakDb = peakAbs > 0 ? 20.0 * Math.log10(peakAbs) : Double.NEGATIVE_INFINITY;
            double meanSq = sumSq / sampleCount;
            latchedRmsDb = meanSq > 0 ? 10.0 * Math.log10(meanSq) : Double.NEGATIVE_INFINITY;
            // Simple LUFS approximation: K-weighting omitted for potato safety.
            latchedLufs = latchedRmsDb;
            latchedClipping = clipping;
        }

        // Reset window
        peakAbs = 0f;
        sumSq = 0.0;
        sampleCount = 0;
        clipping = false;
    }

    // ── Status reads (any thread) ───────────────────────────────────

    /** Last latched peak in dBFS, or null if no data. */
    public Double getPeakDb() {
        double v = latchedPeakDb;
        return Double.isInfinite(v) ? null : v;
    }

    /** Last latched RMS in dBFS, or null if no data. */
    public Double getRmsDb() {
        double v = latchedRmsDb;
        return Double.isInfinite(v) ? null : v;
    }

    /** Last latched LUFS (approximation), or null if no data. */
    public Double getLufs() {
        double v = latchedLufs;
        return Double.isInfinite(v) ? null : v;
    }

    /** True if clipping occurred in the last latched window. */
    public boolean isClipping() {
        return latchedClipping;
    }

    /** Reset all state (accumulators + latched values). */
    public synchronized void reset() {
        peakAbs = 0f;
        sumSq = 0.0;
        sampleCount = 0;
        clipping = false;
        latchedPeakDb = Double.NEGATIVE_INFINITY;
        latchedRmsDb = Double.NEGATIVE_INFINITY;
        latchedLufs = Double.NEGATIVE_INFINITY;
        latchedClipping = false;
    }
}
