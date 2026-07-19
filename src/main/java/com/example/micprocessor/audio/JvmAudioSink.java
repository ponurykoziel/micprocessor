package com.example.micprocessor.audio;

import javax.sound.sampled.*;
import java.util.*;

/**
 * JVM audio sink backed by {@code javax.sound.sampled.SourceDataLine}.
 */
public class JvmAudioSink implements AudioSink {

    private final String mixerName;
    private SourceDataLine line;
    private AudioFormatSpec format;
    private byte[] byteBuffer;
    private int bytesPerFrame;

    public JvmAudioSink(String mixerName) {
        this.mixerName = mixerName;
    }

    @Override
    public void open(AudioFormatSpec spec) throws Exception {
        this.format = spec;
        this.bytesPerFrame = spec.bytesPerFrame();

        AudioFormat jFormat = new AudioFormat(
                spec.sampleRate(), spec.bitDepth(), spec.channels(),
                spec.signed(), spec.bigEndian());
        Mixer mixer = findMixer(mixerName);
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, jFormat);
        if (mixer != null && mixer.isLineSupported(info)) {
            line = (SourceDataLine) mixer.getLine(info);
        } else {
            line = (SourceDataLine) AudioSystem.getLine(info);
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
    public void write(float[] buffer, int count) {
        int bytesNeeded = count * bytesPerFrame;
        if (byteBuffer == null || byteBuffer.length < bytesNeeded) {
            byteBuffer = new byte[bytesNeeded];
        }

        int ch = format.channels();
        int bits = format.bitDepth();
        boolean signed = format.signed();
        boolean be = format.bigEndian();

        for (int i = 0; i < count; i++) {
            float s = Math.max(-1f, Math.min(1f, buffer[i]));
            for (int c = 0; c < ch; c++) {
                writeSample(byteBuffer, (i * ch + c) * (bits / 8), s, bits, signed, be);
            }
        }
        line.write(byteBuffer, 0, bytesNeeded);
    }

    @Override
    public String getName() { return mixerName != null ? mixerName : "Default Output"; }

    // ── Helpers ────────────────────────────────────────────────────

    private static Mixer findMixer(String name) {
        if (name == null || name.isBlank()) return null;
        for (Mixer.Info info : AudioSystem.getMixerInfo()) {
            if (info.getName().equals(name)) return AudioSystem.getMixer(info);
        }
        return null;
    }

    private static void writeSample(byte[] buf, int offset, float sample,
                                     int bits, boolean signed, boolean bigEndian) {
        if (bits == 8) {
            buf[offset] = signed ? (byte) (sample * 127f) : (byte) ((sample * 127f) + 128);
        } else if (bits == 16) {
            short val = (short) (sample * 32767f);
            if (bigEndian) { buf[offset] = (byte) ((val >> 8) & 0xFF); buf[offset + 1] = (byte) (val & 0xFF); }
            else { buf[offset] = (byte) (val & 0xFF); buf[offset + 1] = (byte) ((val >> 8) & 0xFF); }
        } else if (bits == 24) {
            int val = (int) (sample * 8388607f);
            if (bigEndian) { buf[offset] = (byte) ((val >> 16) & 0xFF); buf[offset + 1] = (byte) ((val >> 8) & 0xFF); buf[offset + 2] = (byte) (val & 0xFF); }
            else { buf[offset] = (byte) (val & 0xFF); buf[offset + 1] = (byte) ((val >> 8) & 0xFF); buf[offset + 2] = (byte) ((val >> 16) & 0xFF); }
        }
    }
}
