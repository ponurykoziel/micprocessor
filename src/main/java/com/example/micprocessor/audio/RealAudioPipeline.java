package com.example.micprocessor.audio;

import org.jboss.logging.Logger;

import javax.sound.sampled.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Real audio pipeline backed by {@code javax.sound.sampled}.
 * <p>
 * Builds an effect chain on start. Samples flow through each non-bypassed
 * effect in order, then through a master volume/mute stage, then to speakers.
 * </p>
 */
public class RealAudioPipeline implements AudioPipeline {

    private static final Logger LOG = Logger.getLogger(RealAudioPipeline.class);

    private static final int BUFFER_SIZE = 4096;
    private static final int METER_WINDOW_SAMPLES = 22050;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean muted = new AtomicBoolean(false);

    private volatile double volume = 1.0;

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

    // ── Effect chain ────────────────────────────────────────────────

    private final Map<Integer, AudioEffect> effects = new ConcurrentHashMap<>();
    private final List<Integer> chainOrder = new ArrayList<>();

    // ── Device enumeration ──────────────────────────────────────────

    @Override
    public List<Map<String, String>> listInputDevices() {
        List<Map<String, String>> devices = new ArrayList<>();
        Mixer.Info[] infos = AudioSystem.getMixerInfo();
        for (Mixer.Info info : infos) {
            try {
                Mixer mixer = AudioSystem.getMixer(info);
                for (Line.Info li : mixer.getTargetLineInfo()) {
                    if (li instanceof DataLine.Info && ((DataLine.Info) li).getFormats().length > 0) {
                        Map<String, String> d = new LinkedHashMap<>();
                        d.put("name", info.getName());
                        d.put("description", info.getDescription());
                        d.put("vendor", info.getVendor());
                        devices.add(d);
                        break;
                    }
                }
            } catch (Exception e) { /* skip */ }
        }
        return devices;
    }

    @Override
    public List<Map<String, String>> listOutputDevices() {
        List<Map<String, String>> devices = new ArrayList<>();
        Mixer.Info[] infos = AudioSystem.getMixerInfo();
        for (Mixer.Info info : infos) {
            try {
                Mixer mixer = AudioSystem.getMixer(info);
                for (Line.Info li : mixer.getSourceLineInfo()) {
                    if (li instanceof DataLine.Info && ((DataLine.Info) li).getFormats().length > 0) {
                        Map<String, String> d = new LinkedHashMap<>();
                        d.put("name", info.getName());
                        d.put("description", info.getDescription());
                        d.put("vendor", info.getVendor());
                        devices.add(d);
                        break;
                    }
                }
            } catch (Exception e) { /* skip */ }
        }
        return devices;
    }

    // ── Pipeline lifecycle ──────────────────────────────────────────

    @Override
    public void start(String inputName, String outputName) {
        if (running.get()) return;

        try {
            AudioFormat format = negotiateFormat(inputName);
            activeFormat = format;

            micLine = openTargetLine(format, inputName);
            micLine.open(format, BUFFER_SIZE);
            micLine.start();

            speakerLine = openSourceLine(format, outputName);
            speakerLine.open(format, BUFFER_SIZE);
            speakerLine.start();

            this.currentInputName = inputName;
            this.currentOutputName = outputName;

            buildChain();

            running.set(true);
            processingThread = new Thread(this::processLoop, "audio-pipeline");
            processingThread.setDaemon(true);
            processingThread.start();

            LOG.infof("Audio pipeline started. Input: %s, Output: %s, Format: %s, Effects: %d",
                    inputName != null ? inputName : "default",
                    outputName != null ? outputName : "default",
                    format, effects.size());
        } catch (LineUnavailableException e) {
            LOG.error("Failed to start audio pipeline", e);
            throw new RuntimeException("Audio device unavailable: " + e.getMessage(), e);
        }
    }

    private void buildChain() {
        effects.clear();
        chainOrder.clear();

        // Map UI effectIds to effect instances
        // 1: EQ, 2: Gain, 3: Distortion, 4: Compressor1, 8: Compressor2,
        // 5: Limiter, 6: Delay, 7: Output Gain
        int[] ids = {1, 2, 3, 4, 8, 5, 6, 7};
        for (int id : ids) {
            AudioEffect fx = createEffect(id);
            if (fx != null) {
                // Pass sample rate to EQ
                if (fx instanceof EqEffect eq && activeFormat != null) {
                    eq.setSampleRate(activeFormat.getSampleRate());
                }
                effects.put(id, fx);
                chainOrder.add(id);
            }
        }
    }

    private AudioEffect createEffect(int effectId) {
        switch (effectId) {
            case 1:  return new EqEffect();          // Parametric EQ
            case 2:  return new GainEffect();        // Input Gain
            case 3:  return new DistortionEffect();  // Distortion
            case 4:  return new CompressorEffect();  // Compressor 1
            case 8:  return new CompressorEffect();  // Compressor 2
            case 5:  return new LimiterEffect();     // Limiter
            case 6:  return new DelayEffect();        // Delay
            case 7:  return new GainEffect();        // Output Gain
            default: return null;
        }
    }

    @Override
    public void stop() {
        running.set(false);
        if (processingThread != null) {
            try { processingThread.join(2000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        if (micLine != null) { micLine.stop(); micLine.close(); micLine = null; }
        if (speakerLine != null) { speakerLine.stop(); speakerLine.close(); speakerLine = null; }
        activeFormat = null;
        effects.clear();
        chainOrder.clear();
        inputPeakDb = Double.NEGATIVE_INFINITY;
        inputRmsDb = Double.NEGATIVE_INFINITY;
        outputPeakDb = Double.NEGATIVE_INFINITY;
        outputRmsDb = Double.NEGATIVE_INFINITY;
        LOG.info("Audio pipeline stopped");
    }

    @Override
    public boolean isRunning() { return running.get(); }

    // ── Global parameters ───────────────────────────────────────────

    @Override public void setVolume(double v) { this.volume = Math.max(0, v); }
    @Override public void setMuted(boolean m) { this.muted.set(m); }
    @Override public double getVolume() { return volume; }
    @Override public boolean isMuted() { return muted.get(); }
    @Override public String getCurrentInputName() { return currentInputName; }
    @Override public String getCurrentOutputName() { return currentOutputName; }

    @Override
    public String getFormatDescription() {
        AudioFormat fmt = activeFormat;
        if (fmt == null) return null;
        return String.format("%.0f Hz / %d-bit / %d ch / %s / %s",
                fmt.getSampleRate(), fmt.getSampleSizeInBits(), fmt.getChannels(),
                fmt.getEncoding() == AudioFormat.Encoding.PCM_SIGNED ? "signed" : "unsigned",
                fmt.isBigEndian() ? "BE" : "LE");
    }

    // ── Level metering ──────────────────────────────────────────────

    @Override public Double getInputPeakDb() { double v = inputPeakDb; return Double.isInfinite(v) ? null : v; }
    @Override public Double getInputRmsDb() { double v = inputRmsDb; return Double.isInfinite(v) ? null : v; }
    @Override public Double getOutputPeakDb() { double v = outputPeakDb; return Double.isInfinite(v) ? null : v; }
    @Override public Double getOutputRmsDb() { double v = outputRmsDb; return Double.isInfinite(v) ? null : v; }

    // ── Effect chain API ────────────────────────────────────────────

    @Override
    public void setEffectParam(int effectId, String key, double value) {
        AudioEffect fx = effects.get(effectId);
        if (fx != null) fx.setParam(key, value);
    }

    @Override
    public void setEffectBypass(int effectId, boolean bypass) {
        AudioEffect fx = effects.get(effectId);
        if (fx != null) fx.setBypass(bypass);
    }

    @Override
    public Map<Integer, Map<String, Object>> getEffectStates() {
        Map<Integer, Map<String, Object>> result = new LinkedHashMap<>();
        for (int id : chainOrder) {
            AudioEffect fx = effects.get(id);
            if (fx != null) {
                Map<String, Object> state = new LinkedHashMap<>();
                state.put("bypassed", fx.isBypassed());
                state.put("params", fx.getParams());
                result.put(id, state);
            }
        }
        return result;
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
        if (candidates.isEmpty()) return new AudioFormat(44100f, 16, 1, true, false);

        AudioFormat best = null;
        int bestScore = -1;
        for (AudioFormat f : candidates) {
            int score = scoreFormat(f);
            if (score > bestScore) { bestScore = score; best = f; }
        }
        if (best == null) return new AudioFormat(44100f, 16, 1, true, false);
        if (best.getSampleRate() == AudioSystem.NOT_SPECIFIED) {
            best = new AudioFormat(44100f, best.getSampleSizeInBits(), best.getChannels(),
                    best.getEncoding() == AudioFormat.Encoding.PCM_SIGNED, best.isBigEndian());
        }
        return best;
    }

    private int scoreFormat(AudioFormat f) {
        int score = 0;
        float rate = f.getSampleRate();
        if (rate == 44100f) score += 100; else if (rate == 48000f) score += 90; else if (rate > 0 && rate <= 96000) score += 50;
        int bits = f.getSampleSizeInBits();
        if (bits == 16) score += 50; else if (bits == 24) score += 30; else if (bits == 8) score += 10;
        int ch = f.getChannels();
        if (ch == 1) score += 30; else if (ch == 2) score += 15;
        if (f.getEncoding() == AudioFormat.Encoding.PCM_SIGNED) score += 20;
        if (!f.isBigEndian()) score += 10;
        return score;
    }

    private Mixer getMixer(String mixerName) throws LineUnavailableException {
        if (mixerName == null || mixerName.isBlank()) return AudioSystem.getMixer(null);
        Mixer.Info targetInfo = findMixer(mixerName);
        if (targetInfo == null) return AudioSystem.getMixer(null);
        return AudioSystem.getMixer(targetInfo);
    }

    private TargetDataLine openTargetLine(AudioFormat format, String mixerName) throws LineUnavailableException {
        Mixer mixer = getMixer(mixerName);
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);
        return mixer.isLineSupported(info) ? (TargetDataLine) mixer.getLine(info) : (TargetDataLine) AudioSystem.getLine(info);
    }

    private SourceDataLine openSourceLine(AudioFormat format, String mixerName) throws LineUnavailableException {
        Mixer mixer = getMixer(mixerName);
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
        return mixer.isLineSupported(info) ? (SourceDataLine) mixer.getLine(info) : (SourceDataLine) AudioSystem.getLine(info);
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
        int channels = fmt.getChannels();
        int bits = fmt.getSampleSizeInBits();
        boolean signed = fmt.getEncoding() == AudioFormat.Encoding.PCM_SIGNED;
        boolean bigEndian = fmt.isBigEndian();
        int bytesPerSample = bits / 8;

        byte[] buffer = new byte[BUFFER_SIZE];

        float inPeakAcc = 0;
        double inSumSqAcc = 0;
        float outPeakAcc = 0;
        double outSumSqAcc = 0;
        int meterCount = 0;

        while (running.get()) {
            int bytesRead = micLine.read(buffer, 0, buffer.length);
            if (bytesRead <= 0) continue;

            int frames = bytesRead / (bytesPerSample * channels);
            float[] samples = new float[frames];

            // Unpack
            for (int i = 0; i < frames; i++) {
                float sum = 0;
                for (int ch = 0; ch < channels; ch++) {
                    sum += readSample(buffer, (i * channels + ch) * bytesPerSample, bits, signed, bigEndian);
                }
                samples[i] = sum / channels;
            }

            // ── Input metering ──────────────────────────────────
            for (int i = 0; i < frames; i++) {
                float abs = Math.abs(samples[i]);
                if (abs > inPeakAcc) inPeakAcc = abs;
                inSumSqAcc += (double) samples[i] * samples[i];
            }

            // ── Effect chain ────────────────────────────────────
            for (int id : chainOrder) {
                AudioEffect fx = effects.get(id);
                if (fx != null && !fx.isBypassed()) {
                    fx.process(samples, frames);
                }
            }

            // ── Master volume + mute ────────────────────────────
            float vol = muted.get() ? 0 : (float) volume;
            if (vol != 1f) {
                for (int i = 0; i < frames; i++) {
                    samples[i] *= vol;
                }
            }

            // ── Output metering ─────────────────────────────────
            for (int i = 0; i < frames; i++) {
                float abs = Math.abs(samples[i]);
                if (abs > outPeakAcc) outPeakAcc = abs;
                outSumSqAcc += (double) samples[i] * samples[i];
            }

            meterCount += frames;
            if (meterCount >= METER_WINDOW_SAMPLES) {
                inputPeakDb = inPeakAcc > 0 ? 20.0 * Math.log10(inPeakAcc) : Double.NEGATIVE_INFINITY;
                inputRmsDb = inSumSqAcc > 0 ? 20.0 * Math.log10(Math.sqrt(inSumSqAcc / meterCount)) : Double.NEGATIVE_INFINITY;
                outputPeakDb = outPeakAcc > 0 ? 20.0 * Math.log10(outPeakAcc) : Double.NEGATIVE_INFINITY;
                outputRmsDb = outSumSqAcc > 0 ? 20.0 * Math.log10(Math.sqrt(outSumSqAcc / meterCount)) : Double.NEGATIVE_INFINITY;
                inPeakAcc = 0; inSumSqAcc = 0; outPeakAcc = 0; outSumSqAcc = 0; meterCount = 0;
            }

            // Repack
            byte[] outBytes = new byte[frames * channels * bytesPerSample];
            for (int i = 0; i < frames; i++) {
                float s = Math.max(-1f, Math.min(1f, samples[i]));
                for (int ch = 0; ch < channels; ch++) {
                    writeSample(outBytes, (i * channels + ch) * bytesPerSample, s, bits, signed, bigEndian);
                }
            }
            speakerLine.write(outBytes, 0, outBytes.length);
        }
    }

    private float readSample(byte[] buf, int offset, int bits, boolean signed, boolean bigEndian) {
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

    private void writeSample(byte[] buf, int offset, float sample, int bits, boolean signed, boolean bigEndian) {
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
