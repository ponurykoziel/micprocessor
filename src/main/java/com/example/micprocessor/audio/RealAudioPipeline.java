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

    private final MeterEngine inputMeter = new MeterEngine();
    private final MeterEngine outputMeter = new MeterEngine();

    // ── Effect chain ────────────────────────────────────────────────

    private final EffectChain chain = new EffectChain();

    // ── Device enumeration ──────────────────────────────────────────

    @Override
    public List<Map<String, String>> listInputDevices() {
        List<Map<String, String>> devices = JvmDeviceLister.listInputs();
        appendWebDevice(devices, "input");
        return devices;
    }

    @Override
    public List<Map<String, String>> listOutputDevices() {
        List<Map<String, String>> devices = JvmDeviceLister.listOutputs();
        appendWebDevice(devices, "output");
        return devices;
    }

    private static void appendWebDevice(List<Map<String, String>> devices, String kind) {
        Map<String, String> web = new LinkedHashMap<>();
        web.put("name", "Web (browser)");
        web.put("description", "Browser " + kind + " via Web Audio API — use mic from website, speakers from hardware, or vice versa");
        web.put("vendor", "MicProcessor Web Audio");
        devices.add(web);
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
                    format, chain.size());
        } catch (LineUnavailableException e) {
            LOG.error("Failed to start audio pipeline", e);
            throw new RuntimeException("Audio device unavailable: " + e.getMessage(), e);
        }
    }

    private void buildChain() {
        // Clear and rebuild with default effects
        // Map UI effectIds to effect instances
        // 1: EQ, 2: Gain, 3: Distortion, 4: Compressor1, 8: Compressor2,
        // 5: Limiter, 6: Delay, 7: Output Gain
        int[] ids = {1, 2, 3, 4, 8, 5, 6, 7};
        String[] types = {"eq", "gain", "distortion", "compressor", "compressor",
                          "limiter", "delay", "gain"};
        for (int i = 0; i < ids.length; i++) {
            AudioEffect fx = EffectChain.createEffect(types[i]);
            if (fx instanceof EqEffect eq && activeFormat != null) {
                eq.setSampleRate(activeFormat.getSampleRate());
            }
            chain.add(types[i], fx);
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
        inputMeter.reset();
        outputMeter.reset();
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

    @Override public Double getInputPeakDb()  { return inputMeter.getPeakDb(); }
    @Override public Double getInputRmsDb()   { return inputMeter.getRmsDb(); }
    @Override public Double getOutputPeakDb() { return outputMeter.getPeakDb(); }
    @Override public Double getOutputRmsDb()  { return outputMeter.getRmsDb(); }
    @Override public Double getInputLufs()    { return inputMeter.getLufs(); }
    @Override public Double getOutputLufs()   { return outputMeter.getLufs(); }
    @Override public boolean isInputClipping()  { return inputMeter.isClipping(); }
    @Override public boolean isOutputClipping() { return outputMeter.isClipping(); }

    // ── Effect chain API ────────────────────────────────────────────

    @Override
    public void setEffectParam(int effectId, String key, double value) {
        EffectChain.Entry entry = chain.getEntry(effectId);
        if (entry != null) entry.effect().setParam(key, value);
    }

    @Override
    public void setEffectBypass(int effectId, boolean bypass) {
        EffectChain.Entry entry = chain.getEntry(effectId);
        if (entry != null) entry.effect().setBypass(bypass);
    }

    @Override
    public Map<Integer, Map<String, Object>> getEffectStates() {
        Map<Integer, Map<String, Object>> result = new LinkedHashMap<>();
        for (EffectChain.Entry e : chain.getEntries()) {
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("type", e.type());
            state.put("bypassed", e.effect().isBypassed());
            state.put("mix", e.effect().getMix());
            state.put("params", e.effect().getParams());
            result.put(e.id(), state);
        }
        return result;
    }

    @Override
    public EffectChain getChain() { return chain; }

    @Override
    public void setEffectTrimParam(int effectId, String key, double value) {
        EffectChain.Entry entry = chain.getEntry(effectId);
        if (entry != null) {
            TrimFilter trim = entry.effect().getTrimFilter();
            if (trim != null) trim.setParam(key, value);
        }
    }

    @Override
    public void setEffectTrimBypass(int effectId, boolean bypass) {
        EffectChain.Entry entry = chain.getEntry(effectId);
        if (entry != null) {
            TrimFilter trim = entry.effect().getTrimFilter();
            if (trim != null) trim.setBypass(bypass);
        }
    }

    // ── Chain snapshot (for presets) ────────────────────────────────

    @Override
    public List<EffectSnapshot> getChainSnapshot() {
        List<EffectSnapshot> snapshots = new ArrayList<>();
        for (EffectChain.Entry e : chain.getEntries()) {
            snapshots.add(EffectSnapshot.from(e));
        }
        return snapshots;
    }

    @Override
    public void loadChainSnapshot(List<EffectSnapshot> snapshots) {
        chain.clear();
        if (snapshots == null || snapshots.isEmpty()) return;
        for (EffectSnapshot s : snapshots) {
            AudioEffect effect = EffectChain.createEffect(s.type());
            effect.setBypass(s.bypassed());
            effect.setMix(s.mix());
            for (var param : s.params().entrySet()) {
                effect.setParam(param.getKey(), param.getValue());
            }
            TrimFilter trim = effect.getTrimFilter();
            if (trim != null) {
                trim.setBypass(s.trimBypassed());
                for (var param : s.trimParams().entrySet()) {
                    trim.setParam(param.getKey(), param.getValue());
                }
            }
            if (effect instanceof ChainEffect ce && s.chainPresetId() != null) {
                ce.setPresetId(s.chainPresetId());
                ce.rebuildFrom(s.innerChain());
            }
            chain.add(s.type(), effect);
        }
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
        float sampleRate = fmt.getSampleRate();

        byte[] buffer = new byte[BUFFER_SIZE];

        int meterSampleCount = 0;
        int meterSnapshotEvery = (int) (sampleRate * 0.5); // ~500ms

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

            // Input metering
            inputMeter.feed(samples, frames);

            // Effect chain
            chain.process(samples, frames);

            // Master volume + mute
            float vol = muted.get() ? 0 : (float) volume;
            if (vol != 1f) {
                for (int i = 0; i < frames; i++) {
                    samples[i] *= vol;
                }
            }

            // Output metering
            outputMeter.feed(samples, frames);

            meterSampleCount += frames;
            if (meterSampleCount >= meterSnapshotEvery) {
                inputMeter.snapshot();
                outputMeter.snapshot();
                meterSampleCount = 0;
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
