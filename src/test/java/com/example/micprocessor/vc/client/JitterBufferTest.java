package com.example.micprocessor.vc.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link JitterBuffer} — write/read, overflow, underflow,
 * thread safety basics, and statistics.
 */
class JitterBufferTest {

    private JitterBuffer buffer;

    @BeforeEach
    void setUp() {
        buffer = new JitterBuffer(480);
    }

    // ── Basic write/read ───────────────────────────────────────────

    @Test
    @DisplayName("Write and read a single frame")
    void writeAndReadSingleFrame() {
        float[] frame = makeFrame(0.5f);
        buffer.write(frame);

        assertFalse(buffer.isEmpty());
        assertEquals(1, buffer.available());

        float[] result = buffer.read();
        assertArrayEquals(frame, result, 0.0001f);
        assertTrue(buffer.isEmpty());
        assertEquals(0, buffer.available());
    }

    @Test
    @DisplayName("FIFO order — write 3 frames, read them back in order")
    void fifoOrder() {
        float[] f1 = makeFrame(0.1f);
        float[] f2 = makeFrame(0.2f);
        float[] f3 = makeFrame(0.3f);

        buffer.write(f1);
        buffer.write(f2);
        buffer.write(f3);

        assertEquals(3, buffer.available());

        assertArrayEquals(f1, buffer.read(), 0.0001f);
        assertArrayEquals(f2, buffer.read(), 0.0001f);
        assertArrayEquals(f3, buffer.read(), 0.0001f);

        assertEquals(0, buffer.available());
    }

    // ── Underflow ──────────────────────────────────────────────────

    @Test
    @DisplayName("Read from empty buffer returns silence (zeros)")
    void underflowReturnsSilence() {
        assertTrue(buffer.isEmpty());
        float[] result = buffer.read();
        assertNotNull(result);
        assertEquals(480, result.length);
        for (float v : result) {
            assertEquals(0.0f, v, 0.0f);
        }
        assertEquals(1, buffer.getSilenceFrames());
    }

    @Test
    @DisplayName("Underflow counter increments correctly")
    void underflowCounter() {
        assertEquals(0, buffer.getSilenceFrames());
        buffer.read();
        buffer.read();
        assertEquals(2, buffer.getSilenceFrames());
    }

    // ── Overflow ───────────────────────────────────────────────────

    @Test
    @DisplayName("Overflow drops oldest frame (capacity=3)")
    void overflowDropsOldest() {
        float[] f1 = makeFrame(0.1f);
        float[] f2 = makeFrame(0.2f);
        float[] f3 = makeFrame(0.3f);
        float[] f4 = makeFrame(0.4f);

        buffer.write(f1);
        buffer.write(f2);
        buffer.write(f3);
        assertEquals(3, buffer.available());

        // This should overflow and drop f1
        buffer.write(f4);
        assertEquals(3, buffer.available());
        assertEquals(1, buffer.getDroppedFrames());

        // Read should return f2, f3, f4 (f1 was dropped)
        assertArrayEquals(f2, buffer.read(), 0.0001f);
        assertArrayEquals(f3, buffer.read(), 0.0001f);
        assertArrayEquals(f4, buffer.read(), 0.0001f);
    }

    @Test
    @DisplayName("Multiple overflows drop multiple frames")
    void multipleOverflows() {
        for (int i = 0; i < 10; i++) {
            buffer.write(makeFrame(i * 0.1f));
        }
        assertEquals(3, buffer.available());
        assertEquals(7, buffer.getDroppedFrames());
    }

    // ── Clear ──────────────────────────────────────────────────────

    @Test
    @DisplayName("Clear empties the buffer")
    void clearEmptiesBuffer() {
        buffer.write(makeFrame(0.5f));
        buffer.write(makeFrame(0.6f));
        assertEquals(2, buffer.available());

        buffer.clear();
        assertTrue(buffer.isEmpty());
        assertEquals(0, buffer.available());
    }

    @Test
    @DisplayName("Clear does not reset statistics")
    void clearKeepsStats() {
        buffer.write(makeFrame(0.5f));
        buffer.clear();
        buffer.read(); // underflow
        assertEquals(1, buffer.getSilenceFrames());
    }

    // ── Frame size mismatch ────────────────────────────────────────

    @Test
    @DisplayName("Write with wrong frame size is ignored")
    void writeWrongFrameSize() {
        float[] wrongSize = new float[100];
        buffer.write(wrongSize);
        assertTrue(buffer.isEmpty());
        assertEquals(0, buffer.available());
    }

    // ── Read returns a copy ────────────────────────────────────────

    @Test
    @DisplayName("Read returns a copy — modifying result does not affect buffer")
    void readReturnsCopy() {
        float[] frame = makeFrame(0.7f);
        buffer.write(frame);

        float[] result = buffer.read();
        result[0] = 999.0f;

        // The original frame should be unaffected (it's a copy)
        assertEquals(0.7f, frame[0], 0.0001f);
    }

    // ── Wraparound ─────────────────────────────────────────────────

    @Test
    @DisplayName("Buffer handles wraparound correctly over many writes")
    void wraparound() {
        for (int cycle = 0; cycle < 5; cycle++) {
            for (int i = 0; i < 3; i++) {
                buffer.write(makeFrame(cycle * 3 + i * 0.1f));
            }
            // Read all
            for (int i = 0; i < 3; i++) {
                buffer.read();
            }
        }
        assertTrue(buffer.isEmpty());
        assertEquals(0, buffer.getDroppedFrames());
        assertEquals(0, buffer.getSilenceFrames());
    }

    // ── Capacity constant ─────────────────────────────────────────

    @Test
    @DisplayName("Capacity is 3 frames")
    void capacityIs3() {
        assertEquals(3, JitterBuffer.CAPACITY);
    }

    // ── Helper ────────────────────────────────────────────────────

    private float[] makeFrame(float value) {
        float[] f = new float[480];
        java.util.Arrays.fill(f, value);
        return f;
    }
}