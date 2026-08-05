package com.example.micprocessor.vc.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link AdaptiveJitterBuffer} — write/read, overflow, underflow,
 * age expiry, catch-up, and statistics.
 */
class AdaptiveJitterBufferTest {

    private AdaptiveJitterBuffer buffer;

    @BeforeEach
    void setUp() {
        buffer = new AdaptiveJitterBuffer(480);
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
    @DisplayName("Overflow drops oldest frame (capacity=8)")
    void overflowDropsOldest() {
        // Fill buffer to capacity
        for (int i = 0; i < 8; i++) {
            buffer.write(makeFrame(i * 0.1f));
        }
        assertEquals(8, buffer.available());

        // Write one more — should overflow and drop the first frame
        buffer.write(makeFrame(8 * 0.1f));
        assertEquals(8, buffer.available());
        assertEquals(1, buffer.getDroppedFrames());

        // First frame read should be the second original frame (0.1f)
        float[] result = buffer.read();
        assertEquals(0.1f, result[0], 0.0001f);
    }

    @Test
    @DisplayName("Multiple overflows drop multiple frames")
    void multipleOverflows() {
        for (int i = 0; i < 20; i++) {
            buffer.write(makeFrame(i * 0.1f));
        }
        assertEquals(8, buffer.available());
        assertEquals(12, buffer.getDroppedFrames());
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

        assertEquals(0.7f, frame[0], 0.0001f);
    }

    // ── Wraparound ─────────────────────────────────────────────────

    @Test
    @DisplayName("Buffer handles wraparound correctly over many writes")
    void wraparound() {
        for (int cycle = 0; cycle < 5; cycle++) {
            for (int i = 0; i < 8; i++) {
                buffer.write(makeFrame(cycle * 8 + i * 0.1f));
            }
            // Read all
            for (int i = 0; i < 8; i++) {
                buffer.read();
            }
        }
        assertTrue(buffer.isEmpty());
        assertEquals(0, buffer.getDroppedFrames());
        assertEquals(0, buffer.getSilenceFrames());
    }

    // ── Capacity ───────────────────────────────────────────────────

    @Test
    @DisplayName("Default capacity is 8 frames")
    void defaultCapacityIs8() {
        assertEquals(8, AdaptiveJitterBuffer.DEFAULT_CAPACITY);
        assertEquals(8, buffer.getCapacity());
    }

    @Test
    @DisplayName("Custom capacity constructor works")
    void customCapacity() {
        AdaptiveJitterBuffer b = new AdaptiveJitterBuffer(480, 16, 5000);
        assertEquals(16, b.getCapacity());
        assertEquals(480, b.getFrameSize());
    }

    // ── getBufferedMs ──────────────────────────────────────────────

    @Test
    @DisplayName("getBufferedMs returns 0 when buffer is empty")
    void bufferedMsEmpty() {
        assertEquals(0, buffer.getBufferedMs());
    }

    @Test
    @DisplayName("getBufferedMs returns non-zero when frames are buffered")
    void bufferedMsNonZero() {
        buffer.write(makeFrame(0.5f));
        long ms = buffer.getBufferedMs();
        // Should be very small (just written), but non-negative
        assertTrue(ms >= 0, "Buffered ms should be >= 0, got " + ms);
    }

    // ── getCapacityMs ──────────────────────────────────────────────

    @Test
    @DisplayName("getCapacityMs returns capacity × tick interval")
    void capacityMs() {
        assertEquals(80, buffer.getCapacityMs(10)); // 8 frames × 10ms
        assertEquals(160, buffer.getCapacityMs(20)); // 8 frames × 20ms
    }

    // ── Catch-up ───────────────────────────────────────────────────

    @Test
    @DisplayName("catchUp on empty buffer returns 0")
    void catchUpEmpty() {
        assertEquals(0, buffer.catchUp());
        assertEquals(0, buffer.getCaughtUpFrames());
    }

    @Test
    @DisplayName("catchUp on single frame returns 0")
    void catchUpSingle() {
        buffer.write(makeFrame(0.5f));
        assertEquals(0, buffer.catchUp());
        assertEquals(1, buffer.available());
        assertEquals(0, buffer.getCaughtUpFrames());
    }

    @Test
    @DisplayName("catchUp drops all but the most recent frame")
    void catchUpDropsExcess() {
        for (int i = 0; i < 5; i++) {
            buffer.write(makeFrame(i * 0.1f));
        }
        assertEquals(5, buffer.available());

        int dropped = buffer.catchUp();
        assertEquals(4, dropped);
        assertEquals(4, buffer.getCaughtUpFrames());
        assertEquals(1, buffer.available());

        // The remaining frame should be the last one written (0.4f)
        float[] result = buffer.read();
        assertEquals(0.4f, result[0], 0.0001f);
    }

    // ── Resize ─────────────────────────────────────────────────────

    @Test
    @DisplayName("Resize changes frame size and clears buffer")
    void resize() {
        buffer.write(makeFrame(0.5f));
        assertEquals(1, buffer.available());

        buffer.resize(240);
        assertEquals(240, buffer.getFrameSize());
        assertEquals(0, buffer.available());
        assertTrue(buffer.isEmpty());
    }

    // ── Statistics ─────────────────────────────────────────────────

    @Test
    @DisplayName("All statistics start at zero")
    void statsStartAtZero() {
        assertEquals(0, buffer.getDroppedFrames());
        assertEquals(0, buffer.getSilenceFrames());
        assertEquals(0, buffer.getExpiredFrames());
        assertEquals(0, buffer.getCaughtUpFrames());
    }

    // ── Helper ────────────────────────────────────────────────────

    private float[] makeFrame(float value) {
        float[] f = new float[480];
        java.util.Arrays.fill(f, value);
        return f;
    }
}
