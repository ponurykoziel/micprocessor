package com.example.micprocessor.vc.server;

import java.util.concurrent.locks.ReentrantLock;

import org.jboss.logging.Logger;

/**
 * Server-side playout buffer — a ring buffer that smooths out bursty
 * frame arrival from clients.
 * <p>
 * Each connected client has one playout buffer. Audio frames arrive on
 * the WebSocket message handler thread and are written into the buffer.
 * The tick scheduler reads one frame per tick at a steady rate.
 * </p>
 * <p>
 * <b>Predelay:</b> The buffer only starts returning frames after it has
 * accumulated {@code predelayFrames} frames. This creates a small cushion
 * (e.g. 30ms at 3 frames × 10ms tick) that absorbs jitter and prevents
 * chopping when frames arrive in bursts.
 * </p>
 * <p>
 * <b>Underrun:</b> If the buffer runs dry between ticks, {@link #read()}
 * returns null. The caller (mix-minus) skips that client's audio for
 * that tick — a brief dropout, not chopping.
 * </p>
 * <p>
 * <b>Overflow:</b> If the buffer is full, the oldest frame is dropped.
 * This caps memory and prevents runaway latency.
 * </p>
 */
public class VcPlayoutBuffer {

    private static final Logger LOG = Logger.getLogger(VcPlayoutBuffer.class);

    private final int capacity;
    private final int predelayFrames;
    private final int frameSize;

    private float[][] buffer;
    private final ReentrantLock lock = new ReentrantLock();

    private int writePos = 0;
    private int readPos = 0;
    private int count = 0;

    /** Total frames written (arrived from client). */
    private long totalWritten = 0;
    /** Total frames dropped due to overflow. */
    private long droppedFrames = 0;
    /** Total frames read (consumed by tick). */
    private long totalRead = 0;
    /** Total underruns (read when empty). */
    private long underruns = 0;

    /**
     * @param frameSize       samples per frame (e.g. 480)
     * @param capacity        max frames in the ring buffer
     * @param predelayFrames  minimum frames before playback starts
     */
    public VcPlayoutBuffer(int frameSize, int capacity, int predelayFrames) {
        this.frameSize = frameSize;
        this.capacity = capacity;
        this.predelayFrames = predelayFrames;
        this.buffer = new float[capacity][frameSize];
    }

    /**
     * Convenience constructor with defaults: capacity=100, predelay=10.
     *
     * @param frameSize samples per frame
     */
    public VcPlayoutBuffer(int frameSize) {
        this(frameSize, 100, 10);
    }

    // ── Write (message handler thread) ─────────────────────────────

    /**
     * Write an incoming audio frame into the buffer.
     * Called by the WebSocket message handler when an AUDIO frame arrives.
     *
     * @param frame audio samples (must be frameSize length)
     */
    public void write(float[] frame) {
        if (frame.length != frameSize) {
            LOG.warnf("VcPlayoutBuffer: frame size mismatch (expected %d, got %d)", frameSize, frame.length);
            return;
        }

        lock.lock();
        try {
            if (count >= capacity) {
                // Overflow — drop oldest
                readPos = (readPos + 1) % capacity;
                count--;
                droppedFrames++;
            }

            System.arraycopy(frame, 0, buffer[writePos], 0, frameSize);
            writePos = (writePos + 1) % capacity;
            count++;
            totalWritten++;
        } finally {
            lock.unlock();
        }
    }

    // ── Read (tick scheduler thread) ───────────────────────────────

    /**
     * Read the next audio frame for mixing.
     * <p>
     * Returns null if the buffer hasn't reached the predelay threshold yet,
     * or if the buffer is empty (underrun).
     * </p>
     *
     * @return audio samples (frameSize length), or null if not ready/empty
     */
    public float[] read() {
        lock.lock();
        try {
            // Don't start playing until we have enough frames buffered
            if (totalWritten < predelayFrames) {
                return null;
            }

            if (count == 0) {
                underruns++;
                return null;
            }

            float[] frame = buffer[readPos];
            readPos = (readPos + 1) % capacity;
            count--;
            totalRead++;
            return java.util.Arrays.copyOf(frame, frameSize);
        } finally {
            lock.unlock();
        }
    }

    // ── State queries ──────────────────────────────────────────────

    /**
     * @return number of frames currently buffered
     */
    public int available() {
        lock.lock();
        try {
            return count;
        } finally {
            lock.unlock();
        }
    }

    /**
     * @return true if the buffer has reached the predelay threshold
     */
    public boolean isReady() {
        return totalWritten >= predelayFrames;
    }

    /**
     * @return the configured predelay in frames
     */
    public int getPredelayFrames() {
        return predelayFrames;
    }

    // ── Lifecycle ──────────────────────────────────────────────────

    /**
     * Clear the buffer (does not reset statistics).
     */
    public void clear() {
        lock.lock();
        try {
            writePos = 0;
            readPos = 0;
            count = 0;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Resize for a new frame size. Clears all buffered data.
     */
    public void resize(int newFrameSize) {
        lock.lock();
        try {
            this.buffer = new float[capacity][newFrameSize];
            this.writePos = 0;
            this.readPos = 0;
            this.count = 0;
        } finally {
            lock.unlock();
        }
    }

    // ── Statistics ─────────────────────────────────────────────────

    public long getTotalWritten() { return totalWritten; }
    public long getTotalRead() { return totalRead; }
    public long getDroppedFrames() { return droppedFrames; }
    public long getUnderruns() { return underruns; }
    public int getFrameSize() { return frameSize; }
    public int getCapacity() { return capacity; }
}
