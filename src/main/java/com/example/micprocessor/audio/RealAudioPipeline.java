package com.example.micprocessor.audio;

import org.jboss.logging.Logger;

import javax.sound.sampled.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Real audio pipeline backed by {@code javax.sound.sampled}.
 * <p>
 * This class has zero dependencies on the rest of the application. It can be
 * copied into any JVM project that needs a mic→effects→speakers pipeline.
 * </p>
 */
public class RealAudioPipeline implements AudioPipeline {

    private static final Logger LOG = Logger.getLogger(RealAudioPipeline.class);

    private static final int BUFFER_SIZE = 4096;
    private static final int METER_WINDOW_SAMPLES = 22050; // ~500ms at 44.1k

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean muted = new AtomicBoolean(false);
    private final AtomicBoolean effectOn = new AtomicBoolean(true);
    private final AtomicBoolean bypass = new AtomicBoolean(false);

    private volatile double volume = 1.0;
    private volatile double effectMix = 0.3;
    private volatile double delayTimeMs = 300;
    private volatile double feedback = 0.4;

    private volatile String currentInputName;
    private volatile String currentOutputName;
    private volatile AudioFormat activeFormat;

    private Thread processingThread;
    private TargetDataLine micLine;
    private SourceDataLine speakerLine;

    // ── Level metering ──────────────────────────────────────────────

    private volatile double inputPeakDb = Double.NEGATIVE_INFINITY;
    private volatile double inputRmsDb = Double.NEGATIVE_INFINITY;
    private volatile double outputPeakDb = Double.NEGATIVE_INFINITY;
    private volatile double outputRmsDb = Double.NEGATIVE_INFINITY;

    // ── Device enumeration ──────────────────────────────────────────

    @Override
    public List<Map<String, String>> listInputDevices() {
        List<Map<String, String>> devices = new ArrayList<>();
        Mixer.Info[] infos = AudioSystem.getMixerInfo();
        LOG.infof("Scanning %d mixers for input devices…", infos.length);
        for (Mixer.Info info : infos) {
            try {
                Mixer mixer = AudioSystem.getMixer(info);
                Line.Info[] targetLines = mixer.getTargetLineInfo();
                for (Line.Info li : targetLines) {
                    if (li instanceof DataLine.Info) {
                        AudioFormat[] formats = ((DataLine.Info) li).getFormats();
                        if (formats.length > 0) {
                            Map<String, String> d = new LinkedHashMap<>();
                            d.put("name", info.getName());
                            d.put("description", info.getDescription());
                            d.put("vendor", info.getVendor());
                            devices.add(d);
                            LOG.debugf("  input: %s — %s", info.getName(), info.getDescription());
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                LOG.debugf(e, "Skipping mixer '%s' during input enumeration", info.getName());
            }
        }
        LOG.infof("Found %d input devices", devices.size());
        return devices;
    }

    @Override
    public List<Map<String, String>> listOutputDevices() {
        List<Map<String, String>> devices = new ArrayList<>();
        Mixer.Info[] infos = AudioSystem.getMixerInfo();
        LOG.infof("Scanning %d mixers for output devices…", infos.length);
        for (Mixer.Info info : infos) {
            try {
                Mixer mixer = AudioSystem.getMixer(info);
                Line.Info[] sourceLines = mixer.getSourceLineInfo();
                for (Line.Info li : sourceLines) {
                    if (li instanceof DataLine.Info) {
                        AudioFormat[] formats = ((DataLine.Info) li).getFormats();
                        if (formats.length > 0) {
                            Map<String, String> d = new LinkedHashMap<>();
                            d.put("name", info.getName());
                            d.put("description", info.getDescription());
                            d.put("vendor", info.getVendor());
                            devices.add(d);
                            LOG.debugf("  output: %s — %s", info.getName(), info.getDescription());
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                LOG.debugf(e, "Skipping mixer '%s' during output enumeration", info.getName());
            }
        }
        LOG.infof("Found %d output devices", devices.size());
        return devices;
    }

    // ── Pipeline lifecycle ──────────────────────────────────────────

    @Override
    public void start(String inputName, String outputName) {
        if (running.get()) return;

        try {
            AudioFormat format = negotiateFormat(inputName);
            activeFormat = format;

            LOG.infof("Negotiated format: %s", format);

            micLine = openTargetLine(format, inputName);
            micLine.open(format, BUFFER_SIZE);
            micLine.start();

            speakerLine = openSourceLine(format, outputName);
            speakerLine.open(format, BUFFER_SIZE);
            speakerLine.start();

            this.currentInputName = inputName;
            this.currentOutputName = outputName;

            running.set(true);

            processingThread = new Thread(this::processLoop, "audio-pipeline");
            processingThread.setDaemon(true);
            processingThread.start();

            LOG.infof("Audio pipeline started. Input: %s, Output: %s, Format: %s",
                    inputName != null ? inputName : "default",
                    outputName != null ? outputName : "default",
                    format);
        } catch (LineUnavailableException e) {
            LOG.error("Failed to start audio pipeline", e);
            throw new RuntimeException("Audio device unavailable: " + e.getMessage(), e);
        }
    }

    @Override
    public void stop() {
        running.set(false);

        if (processingThread != null) {
            try {
                processingThread.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        if (micLine != null) {
            micLine.stop();
            micLine.close();
            micLine = null;
        }
        if (speakerLine != null) {
            speakerLine.stop();
            speakerLine.close();
            speakerLine = null;
        }

        activeFormat = null;
        inputPeakDb = Double.NEGATIVE_INFINITY;
        inputRmsDb = Double.NEGATIVE_INFINITY;
        outputPeakDb = Double.NEGATIVE_INFINITY;
        outputRmsDb = Double.NEGATIVE_INFINITY;
        LOG.info("Audio pipeline stopped");
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    // ── Parameter setters ───────────────────────────────────────────

    @Override
    public void setVolume(double v) { this.volume = Math.max(0, v); }
    @Override
    public void setEffectMix(double v) { this.effectMix = Math.max(0, Math.min(1, v)); }
    @Override
    public void setDelayTimeMs(double v) { this.delayTimeMs = Math.max(50, Math.min(1000, v)); }
    @Override
    public void setFeedback(double v) { this.feedback = Math.max(0, Math.min(0.9, v)); }
    @Override
    public void setMuted(boolean m) { this.muted.set(m); }
    @Override
    public void setEffectOn(boolean e) { this.effectOn.set(e); }
    @Override
    public void setBypass(boolean b) { this.bypass.set(b); }

    @Override
    public double getVolume() { return volume; }
    @Override
    public double getEffectMix() { return effectMix; }
    @Override
    public double getDelayTimeMs() { return delayTimeMs; }
    @Override
    public double getFeedback() { return feedback; }
    @Override
    public boolean isMuted() { return muted.get(); }
    @Override
    public boolean isEffectOn() { return effectOn.get(); }
    @Override
    public boolean isBypass() { return bypass.get(); }
    @Override
    public String getCurrentInputName() { return currentInputName; }
    @Override
    public String getCurrentOutputName() { return currentOutputName; }

    @Override
    public String getFormatDescription() {
        AudioFormat fmt = activeFormat;
        if (fmt == null) return null;
        return String.format("%.0f Hz / %d-bit / %d ch / %s / %s",
                fmt.getSampleRate(),
                fmt.getSampleSizeInBits(),
                fmt.getChannels(),
                fmt.getEncoding() == AudioFormat.Encoding.PCM_SIGNED ? "signed" : "unsigned",
                fmt.isBigEndian() ? "BE" : "LE");
    }

    // ── Level metering ──────────────────────────────────────────────

    @Override
    public Double getInputPeakDb() {
        double v = inputPeakDb;
        return Double.isInfinite(v) ? null : v;
    }

    @Override
    public Double getInputRmsDb() {
        double v = inputRmsDb;
        return Double.isInfinite(v) ? null : v;
    }

    @Override
    public Double getOutputPeakDb() {
        double v = outputPeakDb;
        return Double.isInfinite(v) ? null : v;
    }

    @Override
    public Double getOutputRmsDb() {
        double v = outputRmsDb;
        return Double.isInfinite(v) ? null : v;
    }

    // ── Format negotiation ──────────────────────────────────────────

    private AudioFormat negotiateFormat(String mixerName) throws LineUnavailableException {
        Mixer mixer = getMixer(mixerName);

        List<AudioFormat> candidates = new ArrayList<>();
        for (Line.Info li : mixer.getTargetLineInfo()) {
            if (li instanceof DataLine.Info) {
                for (AudioFormat f : ((DataLine.Info) li).getFormats()) {
                    if (f.getEncoding() == AudioFormat.Encoding.PCM_SIGNED
                            || f.getEncoding() == AudioFormat.Encoding.PCM_UNSIGNED) {
                        candidates.add(f);
                    }
                }
            }
        }

        if (candidates.isEmpty()) {
            LOG.warn("No PCM formats found, falling back to default 44.1k/16/mono");
            return new AudioFormat(44100f, 16, 1, true, false);
        }

        AudioFormat best = null;
        int bestScore = -1;

        for (AudioFormat f : candidates) {
            int score = scoreFormat(f);
            if (score > bestScore) {
                bestScore = score;
                best = f;
            }
        }

        if (best == null) {
            return new AudioFormat(44100f, 16, 1, true, false);
        }

        if (best.getSampleRate() == AudioSystem.NOT_SPECIFIED) {
            best = new AudioFormat(44100f, best.getSampleSizeInBits(),
                    best.getChannels(), best.getEncoding() == AudioFormat.Encoding.PCM_SIGNED,
                    best.isBigEndian());
        }

        return best;
    }

    private int scoreFormat(AudioFormat f) {
        int score = 0;

        float rate = f.getSampleRate();
        if (rate == 44100f) score += 100;
        else if (rate == 48000f) score += 90;
        else if (rate > 0 && rate <= 96000) score += 50;

        int bits = f.getSampleSizeInBits();
        if (bits == 16) score += 50;
        else if (bits == 24) score += 30;
        else if (bits == 8) score += 10;
        else if (bits == AudioSystem.NOT_SPECIFIED) score += 0;

        int ch = f.getChannels();
        if (ch == 1) score += 30;
        else if (ch == 2) score += 15;
        else if (ch == AudioSystem.NOT_SPECIFIED) score += 0;

        if (f.getEncoding() == AudioFormat.Encoding.PCM_SIGNED) score += 20;

        if (!f.isBigEndian()) score += 10;

        return score;
    }

    // ── Line opening ────────────────────────────────────────────────

    private Mixer getMixer(String mixerName) throws LineUnavailableException {
        if (mixerName == null || mixerName.isBlank()) {
            return AudioSystem.getMixer(null);
        }
        Mixer.Info targetInfo = findMixer(mixerName);
        if (targetInfo == null) {
            LOG.warnf("Mixer '%s' not found, using default", mixerName);
            return AudioSystem.getMixer(null);
        }
        return AudioSystem.getMixer(targetInfo);
    }

    private TargetDataLine openTargetLine(AudioFormat format, String mixerName) throws LineUnavailableException {
        Mixer mixer = getMixer(mixerName);
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);
        if (mixer.isLineSupported(info)) {
            return (TargetDataLine) mixer.getLine(info);
        }
        LOG.warn("Requested format not supported by mixer, trying system default");
        return (TargetDataLine) AudioSystem.getLine(info);
    }

    private SourceDataLine openSourceLine(AudioFormat format, String mixerName) throws LineUnavailableException {
        Mixer mixer = getMixer(mixerName);
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
        if (mixer.isLineSupported(info)) {
            return (SourceDataLine) mixer.getLine(info);
        }
        LOG.warn("Requested format not supported by output mixer, trying system default");
        return (SourceDataLine) AudioSystem.getLine(info);
    }

    private Mixer.Info findMixer(String name) {
        for (Mixer.Info info : AudioSystem.getMixerInfo()) {
            if (info.getName().equals(name)) return info;
        }
        return null;
    }

    // ── Processing loop ─────────────────────────────────────────────

    private void processLoop() {
        AudioFormat fmt = activeFormat;
        int sampleRate = (int) fmt.getSampleRate();
        int channels = fmt.getChannels();
        int bits = fmt.getSampleSizeInBits();
        boolean signed = fmt.getEncoding() == AudioFormat.Encoding.PCM_SIGNED;
        boolean bigEndian = fmt.isBigEndian();
        int bytesPerSample = bits / 8;

        byte[] buffer = new byte[BUFFER_SIZE];
        int ringSize = sampleRate * 2;
        short[] delayRing = new short[ringSize];
        int ringWritePos = 0;

        // Metering accumulators
        float inPeakAcc = 0;
        double inSumSqAcc = 0;
        float outPeakAcc = 0;
        double outSumSqAcc = 0;
        int meterCount = 0;

        while (running.get()) {
            int bytesRead = micLine.read(buffer, 0, buffer.length);
            if (bytesRead <= 0) continue;

            if (bypass.get()) {
                speakerLine.write(buffer, 0, bytesRead);
                continue;
            }

            int frames = bytesRead / (bytesPerSample * channels);

            int currentDelaySamples = (int) (sampleRate * delayTimeMs / 1000.0);
            if (currentDelaySamples >= ringSize) currentDelaySamples = ringSize - 1;

            float[] drySamples = new float[frames];
            for (int i = 0; i < frames; i++) {
                float sum = 0;
                for (int ch = 0; ch < channels; ch++) {
                    int offset = (i * channels + ch) * bytesPerSample;
                    float sample = readSample(buffer, offset, bits, signed, bigEndian);
                    sum += sample;
                }
                drySamples[i] = sum / channels;
            }

            // ── Input metering ──────────────────────────────────
            for (int i = 0; i < frames; i++) {
                float abs = Math.abs(drySamples[i]);
                if (abs > inPeakAcc) inPeakAcc = abs;
                inSumSqAcc += (double) drySamples[i] * drySamples[i];
            }

            float[] outSamples = new float[frames];

            for (int i = 0; i < frames; i++) {
                float dry = drySamples[i];

                int ringReadPos = (ringWritePos - currentDelaySamples + ringSize) % ringSize;
                float delayed = delayRing[ringReadPos] / 32768f;

                float feedbackInput = dry + delayed * (float) feedback;
                int ringVal = (int) (feedbackInput * 32768f);
                if (ringVal > 32767) ringVal = 32767;
                if (ringVal < -32768) ringVal = -32768;
                delayRing[ringWritePos] = (short) ringVal;
                ringWritePos = (ringWritePos + 1) % ringSize;

                float wet = effectOn.get() ? (float) effectMix : 0;
                float dryMix = 1f - wet;
                float mixed = dry * dryMix + delayed * wet;

                float vol = muted.get() ? 0 : (float) volume;
                mixed *= vol;

                if (mixed > 1f) mixed = 1f;
                if (mixed < -1f) mixed = -1f;

                outSamples[i] = mixed;
            }

            // ── Output metering ─────────────────────────────────
            for (int i = 0; i < frames; i++) {
                float abs = Math.abs(outSamples[i]);
                if (abs > outPeakAcc) outPeakAcc = abs;
                outSumSqAcc += (double) outSamples[i] * outSamples[i];
            }

            meterCount += frames;

            // Publish metering every ~500ms
            if (meterCount >= METER_WINDOW_SAMPLES) {
                inputPeakDb = inPeakAcc > 0 ? 20.0 * Math.log10(inPeakAcc) : Double.NEGATIVE_INFINITY;
                double inRms = Math.sqrt(inSumSqAcc / meterCount);
                inputRmsDb = inRms > 0 ? 20.0 * Math.log10(inRms) : Double.NEGATIVE_INFINITY;

                outputPeakDb = outPeakAcc > 0 ? 20.0 * Math.log10(outPeakAcc) : Double.NEGATIVE_INFINITY;
                double outRms = Math.sqrt(outSumSqAcc / meterCount);
                outputRmsDb = outRms > 0 ? 20.0 * Math.log10(outRms) : Double.NEGATIVE_INFINITY;

                inPeakAcc = 0;
                inSumSqAcc = 0;
                outPeakAcc = 0;
                outSumSqAcc = 0;
                meterCount = 0;
            }

            byte[] outBytes = new byte[frames * channels * bytesPerSample];
            for (int i = 0; i < frames; i++) {
                for (int ch = 0; ch < channels; ch++) {
                    int offset = (i * channels + ch) * bytesPerSample;
                    writeSample(outBytes, offset, outSamples[i], bits, signed, bigEndian);
                }
            }

            speakerLine.write(outBytes, 0, outBytes.length);
        }
    }

    private float readSample(byte[] buf, int offset, int bits, boolean signed, boolean bigEndian) {
        if (bits == 8) {
            if (signed) {
                return buf[offset] / 128f;
            } else {
                return ((buf[offset] & 0xFF) - 128) / 128f;
            }
        } else if (bits == 16) {
            int lo, hi;
            if (bigEndian) {
                hi = buf[offset];
                lo = buf[offset + 1] & 0xFF;
            } else {
                lo = buf[offset] & 0xFF;
                hi = buf[offset + 1];
            }
            short val = (short) ((hi << 8) | lo);
            return val / 32768f;
        } else if (bits == 24) {
            int b0, b1, b2;
            if (bigEndian) {
                b0 = buf[offset];
                b1 = buf[offset + 1] & 0xFF;
                b2 = buf[offset + 2] & 0xFF;
            } else {
                b0 = buf[offset + 2];
                b1 = buf[offset + 1] & 0xFF;
                b2 = buf[offset] & 0xFF;
            }
            int val = (b0 << 16) | (b1 << 8) | b2;
            if ((val & 0x800000) != 0) val |= 0xFF000000;
            return val / 8388608f;
        }
        return 0;
    }

    private void writeSample(byte[] buf, int offset, float sample, int bits, boolean signed, boolean bigEndian) {
        if (bits == 8) {
            if (signed) {
                buf[offset] = (byte) (sample * 127f);
            } else {
                buf[offset] = (byte) ((sample * 127f) + 128);
            }
        } else if (bits == 16) {
            short val = (short) (sample * 32767f);
            if (bigEndian) {
                buf[offset] = (byte) ((val >> 8) & 0xFF);
                buf[offset + 1] = (byte) (val & 0xFF);
            } else {
                buf[offset] = (byte) (val & 0xFF);
                buf[offset + 1] = (byte) ((val >> 8) & 0xFF);
            }
        } else if (bits == 24) {
            int val = (int) (sample * 8388607f);
            if (bigEndian) {
                buf[offset] = (byte) ((val >> 16) & 0xFF);
                buf[offset + 1] = (byte) ((val >> 8) & 0xFF);
                buf[offset + 2] = (byte) (val & 0xFF);
            } else {
                buf[offset] = (byte) (val & 0xFF);
                buf[offset + 1] = (byte) ((val >> 8) & 0xFF);
                buf[offset + 2] = (byte) ((val >> 16) & 0xFF);
            }
        }
    }
}
