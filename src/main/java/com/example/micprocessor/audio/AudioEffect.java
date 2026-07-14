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

    /** All current parameters, for status reporting. */
    Map<String, Double> getParams();
}
