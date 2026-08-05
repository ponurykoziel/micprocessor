package com.example.micprocessor.vc.client;

import java.util.concurrent.locks.ReentrantLock;

import org.jboss.logging.Logger;

/**
 * Client-side jitter buffer — a small ring buffer for smoothing out
 * network timing jitter in received audio frames.
 * <p>
 * Capacity is 3 frames. TCP guarantees ordering, so no out-of-order
 * handling is needed. The sequence counter is for debugging only.
 * </p>
 * <p>
 * Thread safety: the message handler thread calls {@link #write(float[])}
 * on AUDIO arrival, while the playback thread calls {@link #read()} every
 * 10 ms. A {@link ReentrantLock} guards all access.
 * </p>
 */
public class JitterBuffer {

    private static final Logger LOG = Logger.getLogger(JitterBuffer.class);

    /** Ring buffer capacity (number of frames). */
    public static final int CAPACITY = 3;

    private float[][] buffer;
    private int frameSize;
    private final ReentrantLock lock = new ReentrantLock();

    private int writePos = 0;
    private int readPos = 0;
    private int count = 0;

    /** Total frames dropped due to overflow. */
    private long droppedFrames = 0;
    /** Total silence frames inserted due to underflow. */
    private long silenceFrames = 0;

    /**
     * @param frameSize number of float samples per frame (e.g. 480 for v1)
     */
    public JitterBuffer(int frameSize) {
        this.frameSize = frameSize;
        this.buffer = new float[CAPACITY][frameSize];
    }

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
            LOG.warnf("JitterBuffer: frame size mismatch (expected %d, got %d)", frameSize, frame.length);
            return;
        }

        lock.lock();
        try {
            if (count >= CAPACITY) {
                // Overflow — drop oldest by advancing readPos
                readPos = (readPos + 1) % CAPACITY;
                count--;
                droppedFrames++;
            }

            System.arraycopy(frame, 0, buffer[writePos], 0, frameSize);
            writePos = (writePos + 1) % CAPACITY;
            count++;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Read the next audio frame from the buffer.
     * <p>
     * If the buffer is empty (underflow), a silence frame (all zeros) is returned.
     * </p>
     *
     * @return audio samples (frameSize length), never null
     */
    public float[] read() {
        lock.lock();
        try {
            if (count == 0) {
                // Underflow — return silence
                silenceFrames++;
                return new float[frameSize];
            }

            float[] frame = buffer[readPos];
            readPos = (readPos + 1) % CAPACITY;
            count--;
            // Return a copy so the caller can safely hold the reference
            return java.util.Arrays.copyOf(frame, frameSize);
        } finally {
            lock.unlock();
        }
    }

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
     * @return buffered frame count (0 to CAPACITY)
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
     * Clear the buffer.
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
            this.buffer = new float[CAPACITY][newFrameSize];
            this.writePos = 0;
            this.readPos = 0;
            this.count = 0;
        } finally {
            lock.unlock();
        }
    }

    /**
     * @return total frames dropped due to overflow
     */
    public long getDroppedFrames() {
        return droppedFrames;
    }

    /**
     * @return total silence frames inserted due to underflow
     */
    public long getSilenceFrames() {
        return silenceFrames;
    }
}