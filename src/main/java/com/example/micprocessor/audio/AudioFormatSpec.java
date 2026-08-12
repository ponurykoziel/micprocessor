package com.example.micprocessor.audio;

/**
 * Lightweight audio format descriptor, platform-agnostic.
 */
public final class AudioFormatSpec {
    private final float sampleRate;
    private final int bitDepth;
    private final int channels;
    private final boolean signed;
    private final boolean bigEndian;

    public AudioFormatSpec(float sampleRate, int bitDepth, int channels,
                           boolean signed, boolean bigEndian) {
        this.sampleRate = sampleRate;
        this.bitDepth = bitDepth;
        this.channels = channels;
        this.signed = signed;
        this.bigEndian = bigEndian;
    }

    /** CD-quality default. */
    public static AudioFormatSpec cdQuality() {
        return new AudioFormatSpec(44100f, 16, 1, true, false);
    }

    /** Create a format with the given sample rate (16-bit mono). */
    public static AudioFormatSpec of(float sampleRate) {
        return new AudioFormatSpec(sampleRate, 16, 1, true, false);
    }

    public float sampleRate()  { return sampleRate; }
    public int bitDepth()      { return bitDepth; }
    public int channels()      { return channels; }
    public boolean signed()    { return signed; }
    public boolean bigEndian() { return bigEndian; }
    public int bytesPerFrame() { return (bitDepth / 8) * channels; }

    public String describe() {
        return String.format("%.0f Hz / %d-bit / %d ch / %s / %s",
                sampleRate, bitDepth, channels,
                signed ? "signed" : "unsigned",
                bigEndian ? "BE" : "LE");
    }

    @Override
    public String toString() {
        return describe();
    }
}
