package com.example.micprocessor.audio;

import javax.sound.sampled.*;
import java.util.*;

/**
 * JVM audio source backed by {@code javax.sound.sampled.TargetDataLine}.
 */
public class JvmAudioSource implements AudioSource {

    private final String mixerName;
    private TargetDataLine line;
    private AudioFormatSpec format;
    private byte[] byteBuffer;
    private int bytesPerFrame;

    public JvmAudioSource(String mixerName) {
        this.mixerName = mixerName;
    }

    @Override
    public void open(AudioFormatSpec spec) throws Exception {
        this.format = spec;
        this.bytesPerFrame = spec.bytesPerFrame();

        AudioFormat jFormat = toJavaxFormat(spec);
        Mixer mixer = findMixer(mixerName);
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, jFormat);
        if (mixer != null && mixer.isLineSupported(info)) {
            line = (TargetDataLine) mixer.getLine(info);
        } else {
            line = (TargetDataLine) AudioSystem.getLine(info);
        }
        line.open(jFormat, 4096);
    }

    @Override
    public void start() {
        if (line != null) line.start();
    }

    @Override
    public void stop() {
        if (line != null) line.stop();
    }

    @Override
    public void close() {
        if (line != null) {
            line.stop();
            line.close();
            line = null;
        }
    }

    @Override
    public int read(float[] buffer) {
        int bytesNeeded = buffer.length * bytesPerFrame;
        if (byteBuffer == null || byteBuffer.length < bytesNeeded) {
            byteBuffer = new byte[bytesNeeded];
        }
        int bytesRead = line.read(byteBuffer, 0, bytesNeeded);
        if (bytesRead <= 0) return -1;

        int frames = bytesRead / bytesPerFrame;
        int ch = format.channels();
        int bits = format.bitDepth();
        boolean signed = format.signed();
        boolean be = format.bigEndian();

        for (int i = 0; i < frames; i++) {
            float sum = 0;
            for (int c = 0; c < ch; c++) {
                sum += readSample(byteBuffer, (i * ch + c) * (bits / 8), bits, signed, be);
            }
            buffer[i] = sum / ch;
        }
        return frames;
    }

    @Override
    public AudioFormatSpec getFormat() { return format; }

    @Override
    public String getName() { return mixerName != null ? mixerName : "Default Input"; }

    // ── Helpers ────────────────────────────────────────────────────

    private static AudioFormat toJavaxFormat(AudioFormatSpec spec) {
        return new AudioFormat(
                spec.sampleRate(), spec.bitDepth(), spec.channels(),
                spec.signed(), spec.bigEndian());
    }

    private static Mixer findMixer(String name) {
        if (name == null || name.isBlank()) return null;
        for (Mixer.Info info : AudioSystem.getMixerInfo()) {
            if (info.getName().equals(name)) return AudioSystem.getMixer(info);
        }
        return null;
    }

    private static float readSample(byte[] buf, int offset, int bits, boolean signed, boolean bigEndian) {
        if (bits == 8) {
            return signed ? buf[offset] / 128f : ((buf[offset] & 0xFF) - 128) / 128f;
        } else if (bits == 16) {
            int lo, hi;
            if (bigEndian) { hi = buf[offset]; lo = buf[offset + 1] & 0xFF; }
            else { lo = buf[offset] & 0xFF; hi = buf[offset + 1]; }
            return (short) ((hi << 8) | lo) / 32768f;
        } else if (bits == 24) {
            int b0, b1, b2;
            if (bigEndian) { b0 = buf[offset]; b1 = buf[offset + 1] & 0xFF; b2 = buf[offset + 2] & 0xFF; }
            else { b0 = buf[offset + 2]; b1 = buf[offset + 1] & 0xFF; b2 = buf[offset] & 0xFF; }
            int val = (b0 << 16) | (b1 << 8) | b2;
            if ((val & 0x800000) != 0) val |= 0xFF000000;
            return val / 8388608f;
        }
        return 0;
    }
}
