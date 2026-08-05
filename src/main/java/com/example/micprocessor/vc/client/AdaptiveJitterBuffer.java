package com.example.micprocessor.vc.client;

import java.util.concurrent.locks.ReentrantLock;

import org.jboss.logging.Logger;

/**
 * Adaptive jitter buffer — a ring buffer for smoothing out network timing
 * jitter in received audio frames, with silence-gated catch-up.
 * <p>
 * <b>Drop, don't delay forever.</b> Max buffered age is configurable
 * (default 3 seconds). Anything older gets discarded on read. This caps
 * worst-case latency even under extreme jitter.
 * </p>
 * <p>
 * <b>Silence-gated catch-up.</b> When the buffer has accumulated delay
 * and the local input is silent, the caller can invoke {@link #catchUp()}
 * to aggressively drain excess frames. The idea: if the user isn't talking,
 * they won't notice dropped remote audio.
 * </p>
 * <p>
 * Each frame is stamped with {@link System#nanoTime()} on write. The age
 * of the oldest buffered frame is available via {@link #getBufferedMs()}.
 * </p>
 * <p>
 * Thread safety: the message handler thread calls {@link #write(float[])}
 * on AUDIO arrival, while the playback thread calls {@link #read()} every
 * tick. A {@link ReentrantLock} guards all access.
 * </p>
 */
public class AdaptiveJitterBuffer {

    private static final Logger LOG = Logger.getLogger(AdaptiveJitterBuffer.class);

    /** Default ring buffer capacity (number of frames). */
    public static final int DEFAULT_CAPACITY = 8;

    /** Default max buffered age in milliseconds before forced drop. */
    public static final long DEFAULT_MAX_AGE_MS = 3000;

    private final int capacity;
    private final long maxAgeNanos;

    private float[][] buffer;
    private long[] timestamps; // nanoTime per slot
    private int frameSize;
    private final ReentrantLock lock = new ReentrantLock();

    private int writePos = 0;
    private int readPos = 0;
    private int count = 0;

    /** Total frames dropped due to overflow. */
    private long droppedFrames = 0;
    /** Total silence frames inserted due to underflow. */
    private long silenceFrames = 0;
    /** Total frames dropped due to age expiry. */
    private long expiredFrames = 0;
    /** Total frames dropped via catchUp. */
    private long caughtUpFrames = 0;

    /**
     * @param frameSize  number of float samples per frame (e.g. 480 for v1)
     * @param capacity   ring buffer capacity in frames
     * @param maxAgeMs   max buffered age in milliseconds before forced drop
     */
    public AdaptiveJitterBuffer(int frameSize, int capacity, long maxAgeMs) {
        this.frameSize = frameSize;
        this.capacity = capacity;
        this.maxAgeNanos = maxAgeMs * 1_000_000L;
        this.buffer = new float[capacity][frameSize];
        this.timestamps = new long[capacity];
    }

    /**
     * Convenience constructor with default capacity (8) and max age (3000ms).
     *
     * @param frameSize number of float samples per frame
     */
    public AdaptiveJitterBuffer(int frameSize) {
        this(frameSize, DEFAULT_CAPACITY, DEFAULT_MAX_AGE_MS);
    }

    // ── Write ──────────────────────────────────────────────────────

    /**
     * Write a received audio frame into the buffer.
     * <p>
     * If the buffer is full (overflow), the oldest frame is dropped.
     * </p>
     *
     * @param frame audio samples (must be frameSize length)
     */
    public void write(float[] frame) {
        if (frame.length != frameSize) {
            LOG.warnf("AdaptiveJitterBuffer: frame size mismatch (expected %d, got %d)", frameSize, frame.length);
            return;
        }

        lock.lock();
        try {
            if (count >= capacity) {
                // Overflow — drop oldest by advancing readPos
                readPos = (readPos + 1) % capacity;
                count--;
                droppedFrames++;
            }

            System.arraycopy(frame, 0, buffer[writePos], 0, frameSize);
            timestamps[writePos] = System.nanoTime();
            writePos = (writePos + 1) % capacity;
            count++;
        } finally {
            lock.unlock();
        }
    }

    // ── Read ───────────────────────────────────────────────────────

    /**
     * Read the next audio frame from the buffer.
     * <p>
     * If the buffer is empty (underflow), a silence frame (all zeros) is returned.
     * If the oldest frame is older than maxAgeMs, it is dropped and silence
     * is returned instead.
     * </p>
     *
     * @return audio samples (frameSize length), never null
     */
    public float[] read() {
        lock.lock();
        try {
            if (count == 0) {
                silenceFrames++;
                return new float[frameSize];
            }

            // Check age expiry
            long now = System.nanoTime();
            long ageNanos = now - timestamps[readPos];
            if (ageNanos > maxAgeNanos) {
                // Frame too old — drop it and return silence
                readPos = (readPos + 1) % capacity;
                count--;
                expiredFrames++;
                return new float[frameSize];
            }

            float[] frame = buffer[readPos];
            readPos = (readPos + 1) % capacity;
            count--;
            return java.util.Arrays.copyOf(frame, frameSize);
        } finally {
            lock.unlock();
        }
    }

    // ── Catch-up ───────────────────────────────────────────────────

    /**
     * Aggressively drain all but the most recent frame from the buffer.
     * Used when local input is silent to catch up on accumulated delay.
     *
     * @return number of frames dropped
     */
    public int catchUp() {
        lock.lock();
        try {
            if (count <= 1) return 0;
            int dropped = count - 1;
            // Advance readPos to just before writePos (keep the newest frame)
            readPos = (writePos - 1 + capacity) % capacity;
            count = 1;
            caughtUpFrames += dropped;
            return dropped;
        } finally {
            lock.unlock();
        }
    }

    // ── State queries ──────────────────────────────────────────────

    /**
     * Check if the buffer is empty.
     *
     * @return true if no frames are available
     */
    public boolean isEmpty() {
        lock.lock();
        try {
            return count == 0;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Get the number of frames currently buffered.
     *
     * @return buffered frame count (0 to capacity)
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
     * Get the age of the oldest buffered frame in milliseconds.
     *
     * @return buffered milliseconds, or 0 if buffer is empty
     */
    public long getBufferedMs() {
        lock.lock();
        try {
            if (count == 0) return 0;
            long ageNanos = System.nanoTime() - timestamps[readPos];
            return ageNanos / 1_000_000L;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Get the maximum buffer capacity in milliseconds.
     * This is an estimate based on capacity × frame duration.
     *
     * @param tickIntervalMs the tick interval in ms (frame duration)
     * @return capacity in milliseconds
     */
    public long getCapacityMs(int tickIntervalMs) {
        return (long) capacity * tickIntervalMs;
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
     * Resize the buffer for a new frame size. Clears all buffered data.
     *
     * @param newFrameSize new samples per frame
     */
    public void resize(int newFrameSize) {
        lock.lock();
        try {
            this.frameSize = newFrameSize;
            this.buffer = new float[capacity][newFrameSize];
            this.timestamps = new long[capacity];
            this.writePos = 0;
            this.readPos = 0;
            this.count = 0;
        } finally {
            lock.unlock();
        }
    }

    // ── Statistics ─────────────────────────────────────────────────

    /** @return total frames dropped due to overflow */
    public long getDroppedFrames() { return droppedFrames; }

    /** @return total silence frames inserted due to underflow */
    public long getSilenceFrames() { return silenceFrames; }

    /** @return total frames dropped due to age expiry */
    public long getExpiredFrames() { return expiredFrames; }

    /** @return total frames dropped via catchUp */
    public long getCaughtUpFrames() { return caughtUpFrames; }

    /** @return current frame size */
    public int getFrameSize() { return frameSize; }

    /** @return ring buffer capacity in frames */
    public int getCapacity() { return capacity; }
}
