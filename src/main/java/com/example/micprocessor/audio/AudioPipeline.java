package com.example.micprocessor.audio;

import java.util.List;
import java.util.Map;

/**
 * Audio pipeline abstraction.
 */
public interface AudioPipeline {

    // ── Device enumeration ──────────────────────────────────────────

    List<Map<String, String>> listInputDevices();
    List<Map<String, String>> listOutputDevices();

    // ── Lifecycle ───────────────────────────────────────────────────

    void start(String inputName, String outputName);
    void stop();
    boolean isRunning();

    // ── Global parameters ───────────────────────────────────────────

    void setVolume(double v);
    void setMuted(boolean m);

    double getVolume();
    boolean isMuted();

    String getCurrentInputName();
    String getCurrentOutputName();
    String getFormatDescription();

    // ── Level metering ──────────────────────────────────────────────

    Double getInputPeakDb();
    Double getInputRmsDb();
    Double getOutputPeakDb();
    Double getOutputRmsDb();

    // ── Effect chain ────────────────────────────────────────────────

    /** Set a parameter on a specific effect by its UI effectId. */
    void setEffectParam(int effectId, String key, double value);

    /** Bypass or un-bypass a specific effect. */
    void setEffectBypass(int effectId, boolean bypass);

    /** Get all effect states for the status API. */
    Map<Integer, Map<String, Object>> getEffectStates();
}
