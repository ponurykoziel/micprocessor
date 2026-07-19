package com.example.micprocessor.audio;

/**
 * Pluggable audio input source.
 * <p>
 * Implementations can wrap JVM {@code TargetDataLine}, Web Audio streams,
 * file readers, or synthetic signal generators.
 * </p>
 */
public interface AudioSource {

    /** Open the source and prepare for reading. */
    void open(AudioFormatSpec format) throws Exception;

    /** Start streaming. */
    void start();

    /** Stop streaming. */
    void stop();

    /** Release resources. */
    void close();

    /**
     * Read up to {@code buffer.length} frames of interleaved float samples.
     * @return number of frames actually read, or -1 if the source is exhausted.
     */
    int read(float[] buffer);

    /** The format this source is producing. */
    AudioFormatSpec getFormat();

    /** Human-readable name for UI display. */
    String getName();
}
