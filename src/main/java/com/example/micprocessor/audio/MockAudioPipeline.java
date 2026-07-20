package com.example.micprocessor.audio;

import org.jboss.logging.Logger;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Mock audio pipeline for development and testing.
 */
public class MockAudioPipeline implements AudioPipeline {

    private static final Logger LOG = Logger.getLogger(MockAudioPipeline.class);

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean muted = new AtomicBoolean(false);
    private volatile double volume = 1.0;
    private volatile String currentInputName;
    private volatile String currentOutputName;

    private final EffectChain chain = new EffectChain();

    @Override
    public List<Map<String, String>> listInputDevices() {
        List<Map<String, String>> devices = new ArrayList<>();
        Map<String, String> d1 = new LinkedHashMap<>();
        d1.put("name", "Mock Microphone 1");
        d1.put("description", "Virtual input device (mock)");
        d1.put("vendor", "MicProcessor Mock");
        devices.add(d1);
        Map<String, String> d2 = new LinkedHashMap<>();
        d2.put("name", "Mock Microphone 2");
        d2.put("description", "Secondary virtual input (mock)");
        d2.put("vendor", "MicProcessor Mock");
        devices.add(d2);
        Map<String, String> web = new LinkedHashMap<>();
        web.put("name", "Web (browser)");
        web.put("description", "Browser input via Web Audio API — use mic from website, speakers from hardware, or vice versa");
        web.put("vendor", "MicProcessor Web Audio");
        devices.add(web);
        return devices;
    }

    @Override
    public List<Map<String, String>> listOutputDevices() {
        List<Map<String, String>> devices = new ArrayList<>();
        Map<String, String> d1 = new LinkedHashMap<>();
        d1.put("name", "Mock Speakers 1");
        d1.put("description", "Virtual output device (mock)");
        d1.put("vendor", "MicProcessor Mock");
        devices.add(d1);
        Map<String, String> d2 = new LinkedHashMap<>();
        d2.put("name", "Mock Speakers 2");
        d2.put("description", "Secondary virtual output (mock)");
        d2.put("vendor", "MicProcessor Mock");
        devices.add(d2);
        Map<String, String> web = new LinkedHashMap<>();
        web.put("name", "Web (browser)");
        web.put("description", "Browser output via Web Audio API — use mic from website, speakers from hardware, or vice versa");
        web.put("vendor", "MicProcessor Web Audio");
        devices.add(web);
        return devices;
    }

    @Override
    public void start(String inputName, String outputName) {
        if (running.get()) return;
        this.currentInputName = inputName;
        this.currentOutputName = outputName;
        buildChain();
        running.set(true);
        LOG.infof("Mock: pipeline started. Input: %s, Output: %s", inputName, outputName);
    }

    private void buildChain() {
        String[] types = {"eq", "gain", "distortion", "compressor", "compressor",
                          "limiter", "delay", "gain"};
        for (String type : types) {
            chain.add(type, EffectChain.createEffect(type));
        }
    }

    @Override
    public void stop() {
        running.set(false);
        LOG.info("Mock: pipeline stopped");
    }

    @Override public boolean isRunning() { return running.get(); }
    @Override public void setVolume(double v) { this.volume = Math.max(0, v); }
    @Override public void setMuted(boolean m) { this.muted.set(m); }
    @Override public double getVolume() { return volume; }
    @Override public boolean isMuted() { return muted.get(); }
    @Override public String getCurrentInputName() { return currentInputName; }
    @Override public String getCurrentOutputName() { return currentOutputName; }
    @Override public String getFormatDescription() { return running.get() ? "44100 Hz / 16-bit / 1 ch / signed / LE (mock)" : null; }

    @Override public Double getInputPeakDb() { return running.get() ? -12.0 + (Math.random() - 0.5) * 6 : null; }
    @Override public Double getInputRmsDb() { return running.get() ? -18.0 + (Math.random() - 0.5) * 4 : null; }
    @Override public Double getOutputPeakDb() { return running.get() ? -12.0 + (Math.random() - 0.5) * 6 : null; }
    @Override public Double getOutputRmsDb() { return running.get() ? -18.0 + (Math.random() - 0.5) * 4 : null; }
    @Override public Double getInputLufs() { return running.get() ? -20.0 + (Math.random() - 0.5) * 4 : null; }
    @Override public Double getOutputLufs() { return running.get() ? -20.0 + (Math.random() - 0.5) * 4 : null; }
    @Override public boolean isInputClipping() { return false; }
    @Override public boolean isOutputClipping() { return false; }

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
}
