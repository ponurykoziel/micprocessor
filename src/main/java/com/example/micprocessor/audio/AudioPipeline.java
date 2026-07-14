package com.example.micprocessor.audio;

import java.util.List;
import java.util.Map;

/**
 * Audio pipeline abstraction.
 * <p>
 * The frontend talks exclusively to this interface. Whether the backing
 * implementation is real hardware ({@link RealAudioPipeline}) or a mock
 * ({@link MockAudioPipeline}) is decided by the CDI producer
 * ({@link AudioPipelineProducer}) based on {@code micprocessor.audio.enabled}.
 * </p>
 * <p>
 * This package has zero dependencies on the rest of the application. It can be
 * copied into a CLI tool or any other JVM project without modification.
 * </p>
 */
public interface AudioPipeline {

    // ── Device enumeration ──────────────────────────────────────────

    List<Map<String, String>> listInputDevices();

    List<Map<String, String>> listOutputDevices();

    // ── Lifecycle ───────────────────────────────────────────────────

    void start(String inputName, String outputName);

    void stop();

    boolean isRunning();

    // ── Parameters ─────────────────────────────────────────────────

    void setVolume(double v);
    void setEffectMix(double v);
    void setDelayTimeMs(double v);
    void setFeedback(double v);
    void setMuted(boolean m);
    void setEffectOn(boolean e);
    void setBypass(boolean b);

    double getVolume();
    double getEffectMix();
    double getDelayTimeMs();
    double getFeedback();
    boolean isMuted();
    boolean isEffectOn();
    boolean isBypass();

    String getCurrentInputName();
    String getCurrentOutputName();

    /** Human-readable description of the active audio format, or {@code null}. */
    String getFormatDescription();

    // ── Level metering ──────────────────────────────────────────────

    /** Peak level in dB at the pipeline input, or {@code null} if not running. */
    Double getInputPeakDb();

    /** RMS level in dB at the pipeline input, or {@code null} if not running. */
    Double getInputRmsDb();

    /** Peak level in dB at the pipeline output, or {@code null} if not running. */
    Double getOutputPeakDb();

    /** RMS level in dB at the pipeline output, or {@code null} if not running. */
    Double getOutputRmsDb();
}
