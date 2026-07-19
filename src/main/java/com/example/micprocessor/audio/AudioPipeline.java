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

    /** LUFS (loudness) for input. */
    Double getInputLufs();

    /** LUFS (loudness) for output. */
    Double getOutputLufs();

    /** True if input signal clipped (peak > 0 dBFS) in the last window. */
    boolean isInputClipping();

    /** True if output signal clipped (peak > 0 dBFS) in the last window. */
    boolean isOutputClipping();

    // ── Effect chain ────────────────────────────────────────────────

    /** Set a parameter on a specific effect by its chain ID. */
    void setEffectParam(int effectId, String key, double value);

    /** Bypass or un-bypass a specific effect. */
    void setEffectBypass(int effectId, boolean bypass);

    /** Get all effect states for the status API. */
    Map<Integer, Map<String, Object>> getEffectStates();

    /** Get the underlying effect chain (for add/remove/reorder). */
    EffectChain getChain();

    /** Set a trim parameter on a specific effect's wet-channel filter. */
    void setEffectTrimParam(int effectId, String key, double value);

    /** Bypass or un-bypass a specific effect's trim filter. */
    void setEffectTrimBypass(int effectId, boolean bypass);

    // ── Chain snapshot (for presets) ─────────────────────────────────

    /** Capture the full effect chain state as a list of snapshots. */
    List<EffectSnapshot> getChainSnapshot();

    /** Replace the entire effect chain from a list of snapshots. */
    void loadChainSnapshot(List<EffectSnapshot> snapshots);
}
