package com.example.micprocessor.audio;

/**
 * Immutable snapshot of audio level measurements.
 */
public final class MeterSnapshot {
    private final double peakDb;
    private final double rmsDb;
    private final double lufs;
    private final boolean clipping;

    public MeterSnapshot(double peakDb, double rmsDb, double lufs, boolean clipping) {
        this.peakDb = peakDb;
        this.rmsDb = rmsDb;
        this.lufs = lufs;
        this.clipping = clipping;
    }

    /** Maximum peak in dBFS. */
    public double peakDb() { return peakDb; }

    /** RMS level in dBFS. */
    public double rmsDb() { return rmsDb; }

    /** Integrated LUFS (loudness). */
    public double lufs() { return lufs; }

    /** True if any sample exceeded 0 dBFS in this window. */
    public boolean clipping() { return clipping; }

    /** Returns null-safe peak, or {@code null} if no data. */
    public Double peakDbOrNull() {
        return Double.isInfinite(peakDb) || Double.isNaN(peakDb) ? null : peakDb;
    }

    /** Returns null-safe RMS, or {@code null} if no data. */
    public Double rmsDbOrNull() {
        return Double.isInfinite(rmsDb) || Double.isNaN(rmsDb) ? null : rmsDb;
    }

    /** Returns null-safe LUFS, or {@code null} if no data. */
    public Double lufsOrNull() {
        return Double.isInfinite(lufs) || Double.isNaN(lufs) ? null : lufs;
    }
}
