package com.example.micprocessor.vc.protocol;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link VcFrame} — all 6 frame types, encode/decode round-trips,
 * edge cases, and protocol constants.
 */
class VcFrameTest {

    // ── Constants ──────────────────────────────────────────────────

    @Test
    @DisplayName("Audio constants are correct for protocol v1")
    void audioConstants() {
        assertEquals(48_000, VcFrame.SAMPLE_RATE);
        assertEquals(1, VcFrame.CHANNELS);
        assertEquals(480, VcFrame.FRAME_SAMPLES);
        assertEquals(1920, VcFrame.AUDIO_PAYLOAD_BYTES);
        assertEquals(1923, VcFrame.AUDIO_FRAME_BYTES);
        assertEquals(1001, VcFrame.SEQ_WRAP);
    }

    @Test
    @DisplayName("Frame type constants are distinct values")
    void frameTypeConstants() {
        assertEquals(0x01, VcFrame.TYPE_HANDSHAKE);
        assertEquals(0x02, VcFrame.TYPE_HANDSHAKE_ACK);
        assertEquals(0x03, VcFrame.TYPE_AUDIO);
        assertEquals(0x04, VcFrame.TYPE_CONTROL);
        assertEquals(0x05, VcFrame.TYPE_CONTROL_ACK);
        assertEquals(0x06, VcFrame.TYPE_ERROR);
    }

    @Test
    @DisplayName("Control code constants are distinct values")
    void controlCodeConstants() {
        assertEquals(0x01, VcFrame.CTRL_JOIN_ROOM);
        assertEquals(0x02, VcFrame.CTRL_LEAVE_ROOM);
        assertEquals(0x03, VcFrame.CTRL_MUTE);
        assertEquals(0x04, VcFrame.CTRL_UNMUTE);
        assertEquals(0x05, VcFrame.CTRL_LIST_ROOMS);
        assertEquals(0x06, VcFrame.CTRL_CREATE_ROOM);
        assertEquals(0x07, VcFrame.CTRL_PING);
        assertEquals(0x08, VcFrame.CTRL_DISCONNECT);
    }

    // ── HANDSHAKE ──────────────────────────────────────────────────

    @Test
    @DisplayName("HANDSHAKE encode/decode round-trip")
    void handshakeRoundTrip() {
        byte[] frame = VcFrame.encodeHandshake("alice", 1);
        assertEquals(VcFrame.TYPE_HANDSHAKE, VcFrame.getType(frame));

        VcFrame.HandshakeData decoded = VcFrame.decodeHandshake(frame);
        assertEquals("alice", decoded.nickname());
        assertEquals(1, decoded.protocolVersion());
    }

    @Test
    @DisplayName("HANDSHAKE with special characters in nickname")
    void handshakeSpecialChars() {
        byte[] frame = VcFrame.encodeHandshake("user \"quote\" \\back", 1);
        VcFrame.HandshakeData decoded = VcFrame.decodeHandshake(frame);
        assertEquals("user \"quote\" \\back", decoded.nickname());
    }

    @Test
    @DisplayName("HANDSHAKE with empty nickname")
    void handshakeEmptyNickname() {
        byte[] frame = VcFrame.encodeHandshake("", 1);
        VcFrame.HandshakeData decoded = VcFrame.decodeHandshake(frame);
        assertEquals("", decoded.nickname());
    }

    // ── HANDSHAKE_ACK ──────────────────────────────────────────────

    @Test
    @DisplayName("HANDSHAKE_ACK encode/decode round-trip")
    void handshakeAckRoundTrip() {
        byte[] frame = VcFrame.encodeHandshakeAck("abc12345", 48000, 1, 480);
        assertEquals(VcFrame.TYPE_HANDSHAKE_ACK, VcFrame.getType(frame));

        VcFrame.HandshakeAckData decoded = VcFrame.decodeHandshakeAck(frame);
        assertEquals("abc12345", decoded.clientId());
        assertEquals(48000, decoded.sampleRate());
        assertEquals(1, decoded.channels());
        assertEquals(480, decoded.frameSize());
    }

    // ── AUDIO ──────────────────────────────────────────────────────

    @Test
    @DisplayName("AUDIO encode/decode round-trip with known samples")
    void audioRoundTrip() {
        float[] samples = new float[480];
        for (int i = 0; i < 480; i++) {
            samples[i] = (float) Math.sin(i * 0.01);
        }

        byte[] frame = VcFrame.encodeAudioFrame(42, samples);
        assertEquals(VcFrame.TYPE_AUDIO, VcFrame.getType(frame));
        assertEquals(VcFrame.AUDIO_FRAME_BYTES, frame.length);

        assertEquals(42, VcFrame.extractSeqNum(frame));

        float[] decoded = VcFrame.extractSamples(frame);
        assertEquals(480, decoded.length);
        for (int i = 0; i < 480; i++) {
            assertEquals(samples[i], decoded[i], 0.0001f, "sample " + i + " mismatch");
        }
    }

    @Test
    @DisplayName("AUDIO seq number wraps at SEQ_WRAP (1001)")
    void audioSeqWrap() {
        float[] samples = new float[480];
        byte[] frame = VcFrame.encodeAudioFrame(1001, samples);
        assertEquals(0, VcFrame.extractSeqNum(frame), "seq 1001 should wrap to 0");

        byte[] frame2 = VcFrame.encodeAudioFrame(1002, samples);
        assertEquals(1, VcFrame.extractSeqNum(frame2), "seq 1002 should wrap to 1");
    }

    @Test
    @DisplayName("AUDIO seq number 0 stays 0")
    void audioSeqZero() {
        float[] samples = new float[480];
        byte[] frame = VcFrame.encodeAudioFrame(0, samples);
        assertEquals(0, VcFrame.extractSeqNum(frame));
    }

    @Test
    @DisplayName("AUDIO with all-zero samples (silence)")
    void audioSilence() {
        float[] samples = new float[480];
        byte[] frame = VcFrame.encodeAudioFrame(0, samples);
        float[] decoded = VcFrame.extractSamples(frame);
        for (int i = 0; i < 480; i++) {
            assertEquals(0.0f, decoded[i], 0.0f);
        }
    }

    @Test
    @DisplayName("AUDIO with max amplitude samples (1.0 and -1.0)")
    void audioMaxAmplitude() {
        float[] samples = new float[480];
        for (int i = 0; i < 240; i++) {
            samples[i] = 1.0f;
            samples[240 + i] = -1.0f;
        }
        byte[] frame = VcFrame.encodeAudioFrame(0, samples);
        float[] decoded = VcFrame.extractSamples(frame);
        for (int i = 0; i < 240; i++) {
            assertEquals(1.0f, decoded[i], 0.0f);
            assertEquals(-1.0f, decoded[240 + i], 0.0f);
        }
    }

    @Test
    @DisplayName("AUDIO encode with pre-allocated buffer produces same result")
    void audioPreAllocatedBuffer() {
        float[] samples = new float[480];
        for (int i = 0; i < 480; i++) {
            samples[i] = (float) (i / 480.0);
        }
        byte[] target = new byte[VcFrame.AUDIO_FRAME_BYTES];
        int written = VcFrame.encodeAudioFrame(5, samples, target);
        assertEquals(VcFrame.AUDIO_FRAME_BYTES, written);

        byte[] direct = VcFrame.encodeAudioFrame(5, samples);
        assertArrayEquals(direct, target);
    }

    // ── CONTROL ────────────────────────────────────────────────────

    @Test
    @DisplayName("CONTROL encode/decode round-trip")
    void controlRoundTrip() {
        byte[] frame = VcFrame.encodeControl(VcFrame.CTRL_JOIN_ROOM, "{\"roomId\":\"room1\"}");
        assertEquals(VcFrame.TYPE_CONTROL, VcFrame.getType(frame));

        VcFrame.ControlData decoded = VcFrame.decodeControl(frame);
        assertEquals(VcFrame.CTRL_JOIN_ROOM, decoded.controlCode());
        assertEquals("{\"roomId\":\"room1\"}", decoded.jsonBody());
    }

    @Test
    @DisplayName("CONTROL with empty JSON body")
    void controlEmptyBody() {
        byte[] frame = VcFrame.encodeControl(VcFrame.CTRL_PING, "{}");
        VcFrame.ControlData decoded = VcFrame.decodeControl(frame);
        assertEquals(VcFrame.CTRL_PING, decoded.controlCode());
        assertEquals("{}", decoded.jsonBody());
    }

    // ── CONTROL_ACK ────────────────────────────────────────────────

    @Test
    @DisplayName("CONTROL_ACK encode/decode round-trip (success=true)")
    void controlAckSuccessRoundTrip() {
        byte[] frame = VcFrame.encodeControlAck(VcFrame.CTRL_JOIN_ROOM, true,
                "{\"roomId\":\"room1\",\"participants\":[\"alice\",\"bob\"]}");
        assertEquals(VcFrame.TYPE_CONTROL_ACK, VcFrame.getType(frame));

        VcFrame.ControlAckData decoded = VcFrame.decodeControlAck(frame);
        assertEquals(VcFrame.CTRL_JOIN_ROOM, decoded.controlCode());
        assertTrue(decoded.success());
        assertEquals("{\"roomId\":\"room1\",\"participants\":[\"alice\",\"bob\"]}", decoded.jsonBody());
    }

    @Test
    @DisplayName("CONTROL_ACK encode/decode round-trip (success=false)")
    void controlAckFailureRoundTrip() {
        byte[] frame = VcFrame.encodeControlAck(VcFrame.CTRL_JOIN_ROOM, false,
                "{\"message\":\"Unknown room: xyz\"}");
        VcFrame.ControlAckData decoded = VcFrame.decodeControlAck(frame);
        assertEquals(VcFrame.CTRL_JOIN_ROOM, decoded.controlCode());
        assertFalse(decoded.success());
        assertEquals("{\"message\":\"Unknown room: xyz\"}", decoded.jsonBody());
    }

    // ── ERROR ──────────────────────────────────────────────────────

    @Test
    @DisplayName("ERROR encode/decode round-trip")
    void errorRoundTrip() {
        byte[] frame = VcFrame.encodeError(VcFrame.ERR_PROTOCOL_MISMATCH,
                "{\"message\":\"Protocol version mismatch: server expects 1\"}");
        assertEquals(VcFrame.TYPE_ERROR, VcFrame.getType(frame));

        VcFrame.ErrorData decoded = VcFrame.decodeError(frame);
        assertEquals(VcFrame.ERR_PROTOCOL_MISMATCH, decoded.errorCode());
        assertEquals("{\"message\":\"Protocol version mismatch: server expects 1\"}", decoded.jsonMessage());
    }

    // ── getType ────────────────────────────────────────────────────

    @Test
    @DisplayName("getType returns correct type byte for each frame type")
    void getTypeForAllFrameTypes() {
        assertEquals(VcFrame.TYPE_HANDSHAKE,
                VcFrame.getType(VcFrame.encodeHandshake("x", 1)));
        assertEquals(VcFrame.TYPE_HANDSHAKE_ACK,
                VcFrame.getType(VcFrame.encodeHandshakeAck("c", 48000, 1, 480)));
        assertEquals(VcFrame.TYPE_AUDIO,
                VcFrame.getType(VcFrame.encodeAudioFrame(0, new float[480])));
        assertEquals(VcFrame.TYPE_CONTROL,
                VcFrame.getType(VcFrame.encodeControl(VcFrame.CTRL_PING, "{}")));
        assertEquals(VcFrame.TYPE_CONTROL_ACK,
                VcFrame.getType(VcFrame.encodeControlAck(VcFrame.CTRL_PING, true, "{}")));
        assertEquals(VcFrame.TYPE_ERROR,
                VcFrame.getType(VcFrame.encodeError(VcFrame.ERR_SERVER_FULL, "{}")));
    }

    // ── Edge cases ──────────────────────────────────────────────────

    @Test
    @DisplayName("AUDIO frame with seq at boundary (1000 = last valid before wrap)")
    void audioSeqBoundary() {
        float[] samples = new float[480];
        byte[] frame = VcFrame.encodeAudioFrame(1000, samples);
        assertEquals(1000, VcFrame.extractSeqNum(frame));
    }

    @Test
    @DisplayName("HANDSHAKE with unicode nickname")
    void handshakeUnicode() {
        byte[] frame = VcFrame.encodeHandshake("用户🎵", 1);
        VcFrame.HandshakeData decoded = VcFrame.decodeHandshake(frame);
        assertEquals("用户🎵", decoded.nickname());
    }
}