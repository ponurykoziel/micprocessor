package com.example.micprocessor.audio;

import java.util.Random;

/**
 * Shared test utility for deterministic noise generation and buffer assertions.
 * <p>
 * All effects tests use this to generate reproducible input signals and
 * verify that processing produces audible changes.
 * </p>
 */
public class NoiseBuffer {

    private final Random rng;

    /** Create with a fixed seed for reproducibility. */
    public NoiseBuffer(long seed) {
        this.rng = new Random(seed);
    }

    /** Fill buffer with uniform noise in [-1, 1]. */
    public float[] generate(int samples) {
        float[] buf = new float[samples];
        for (int i = 0; i < samples; i++) {
            buf[i] = rng.nextFloat() * 2f - 1f;
        }
        return buf;
    }

    /** Fill buffer with sine wave at given frequency. */
    public static float[] sine(int samples, double freq, double sampleRate) {
        float[] buf = new float[samples];
        for (int i = 0; i < samples; i++) {
            buf[i] = (float) Math.sin(2.0 * Math.PI * freq * i / sampleRate);
        }
        return buf;
    }

    /** True if all samples are zero (within tolerance). */
    public static boolean isSilent(float[] buf, int count) {
        for (int i = 0; i < count; i++) {
            if (Math.abs(buf[i]) > 1e-10f) return false;
        }
        return true;
    }

    /** True if two buffers are sample-identical (within tolerance). */
    public static boolean identical(float[] a, float[] b, int count) {
        for (int i = 0; i < count; i++) {
            if (Math.abs(a[i] - b[i]) > 1e-10f) return false;
        }
        return true;
    }

    /** True if two buffers differ at any sample (within tolerance). */
    public static boolean differs(float[] a, float[] b, int count) {
        return !identical(a, b, count);
    }
}
