package com.example.micprocessor.audio;

import org.jboss.logging.Logger;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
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

    private final Map<Integer, AudioEffect> effects = new ConcurrentHashMap<>();
    private final List<Integer> chainOrder = new ArrayList<>();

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
        effects.clear();
        chainOrder.clear();
        int[] ids = {1, 2, 3, 4, 8, 5, 6, 7};
        for (int id : ids) {
            AudioEffect fx = createEffect(id);
            if (fx != null) {
                effects.put(id, fx);
                chainOrder.add(id);
            }
        }
    }

    private AudioEffect createEffect(int effectId) {
        switch (effectId) {
            case 1:  return new EqEffect();
            case 2:  return new GainEffect();
            case 3:  return new DistortionEffect();
            case 4:  return new CompressorEffect();
            case 8:  return new CompressorEffect();
            case 5:  return new LimiterEffect();
            case 6:  return new DelayEffect();
            case 7:  return new GainEffect();
            default: return null;
        }
    }

    @Override
    public void stop() {
        running.set(false);
        effects.clear();
        chainOrder.clear();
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
}
