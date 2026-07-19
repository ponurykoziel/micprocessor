package com.example.micprocessor.audio;

/**
 * Pluggable audio output sink.
 * <p>
 * Implementations can wrap JVM {@code SourceDataLine}, Web Audio destinations,
 * file writers, or network streams.
 * </p>
 */
public interface AudioSink {

    /** Open the sink and prepare for writing. */
    void open(AudioFormatSpec format) throws Exception;

    /** Start playback. */
    void start();

    /** Stop playback. */
    void stop();

    /** Release resources. */
    void close();

    /**
     * Write {@code count} frames of interleaved float samples.
     */
    void write(float[] buffer, int count);

    /** Human-readable name for UI display. */
    String getName();
}
