package com.example.micprocessor.audio;

import org.jboss.logging.Logger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Mock audio pipeline for development and testing.
 * <p>
 * Returns fake device lists, stores parameters in memory, and simulates
 * start/stop without touching any audio hardware. The frontend works
 * identically regardless of which implementation is active.
 * </p>
 */
public class MockAudioPipeline implements AudioPipeline {

    private static final Logger LOG = Logger.getLogger(MockAudioPipeline.class);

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

    // ── Device enumeration ──────────────────────────────────────────

    @Override
    public List<Map<String, String>> listInputDevices() {
        LOG.info("Mock: enumerating input devices");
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
        LOG.info("Mock: enumerating output devices");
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

    // ── Pipeline lifecycle ──────────────────────────────────────────

    @Override
    public void start(String inputName, String outputName) {
        if (running.get()) {
            LOG.info("Mock: start requested but already running");
            return;
        }
        this.currentInputName = inputName;
        this.currentOutputName = outputName;
        running.set(true);
        LOG.infof("Mock: pipeline started. Input: %s, Output: %s",
                inputName != null ? inputName : "default",
                outputName != null ? outputName : "default");
    }

    @Override
    public void stop() {
        if (!running.get()) return;
        running.set(false);
        LOG.info("Mock: pipeline stopped");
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
        return running.get() ? "44100 Hz / 16-bit / 1 ch / signed / LE (mock)" : null;
    }

    // ── Level metering ──────────────────────────────────────────────

    @Override
    public Double getInputPeakDb() {
        return running.get() ? -12.0 + (Math.random() - 0.5) * 6 : null;
    }

    @Override
    public Double getInputRmsDb() {
        return running.get() ? -18.0 + (Math.random() - 0.5) * 4 : null;
    }

    @Override
    public Double getOutputPeakDb() {
        return running.get() ? -12.0 + (Math.random() - 0.5) * 6 : null;
    }

    @Override
    public Double getOutputRmsDb() {
        return running.get() ? -18.0 + (Math.random() - 0.5) * 4 : null;
    }
}
