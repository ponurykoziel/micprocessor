package com.example.micprocessor.audio;

import java.util.Map;

/**
 * A single audio processing unit in the effect chain.
 * <p>
 * Each effect processes samples in-place. The chain calls
 * {@link #process(float[], int)} for each non-bypassed effect in order.
 * Parameters are set via {@link #setParam(String, double)} and exposed
 * via {@link #getParams()} for the status API.
 * </p>
 * <p>
 * Every effect has two built-in mechanisms:
 * <ul>
 *   <li><b>Bypass</b> — when on, the effect is skipped entirely.</li>
 *   <li><b>Mix</b> (0–100) — blends between the dry (original) and wet
 *       (processed) signal. 0 = fully dry, 100 = fully wet.</li>
 * </ul>
 * </p>
 */
public interface AudioEffect {

    /** Process {@code count} samples in-place. */
    void process(float[] samples, int count);

    /** Set a named parameter. */
    void setParam(String key, double value);

    /** Get a named parameter. */
    double getParam(String key);

    /** Enable or disable this effect in the chain. */
    void setBypass(boolean bypass);

    /** Whether this effect is currently bypassed. */
    boolean isBypassed();

    /** Set wet/dry mix (0–100). 0 = fully dry, 100 = fully wet. */
    void setMix(double mix);

    /** Get current wet/dry mix (0–100). */
    double getMix();

    /** All current parameters, for status reporting. */
    Map<String, Double> getParams();

    /**
     * Notify the effect of the current sample rate.
     * Default is a no-op; effects that depend on timing/frequency
     * should override to recompute coefficients.
     */
    default void setSampleRate(double sampleRate) {}

    /**
     * Get the shared wet-channel trim filter for this effect.
     * Default returns {@code null} — effects that want trim filtering
     * should override to return their {@link TrimFilter} instance.
     */
    default TrimFilter getTrimFilter() { return null; }

    /**
     * Get string-keyed settings (host, nickname, etc.) for effects
     * that have per-instance configuration beyond numeric params.
     * Default returns an empty map.
     */
    default Map<String, String> getSettings() { return Map.of(); }

    /**
     * Set a string-keyed setting. Default is a no-op.
     */
    default void setSetting(String key, String value) {}
}
