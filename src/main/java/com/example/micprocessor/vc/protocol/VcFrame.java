package com.example.micprocessor.vc.protocol;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Voice chat frame codec — encodes and decodes all 6 frame types in the VC protocol v1.
 * <p>
 * Frame format (all multi-byte values little-endian):
 * <pre>
 *   [1B type][payload...]
 * </pre>
 *
 * Frame types:
 * <ul>
 *   <li>0x01 HANDSHAKE  — C→S JSON {nickname, protocolVersion}</li>
 *   <li>0x02 HANDSHAKE_ACK — S→C JSON {clientId, sampleRate, channels, frameSize}</li>
 *   <li>0x03 AUDIO — bidir [2B uint16 seq][480×4B float32 PCM] = 1922 bytes total</li>
 *   <li>0x04 CONTROL — bidir [1B control code][JSON body]</li>
 *   <li>0x05 CONTROL_ACK — S→C [1B control code][1B status 0=fail/1=ok][JSON body]</li>
 *   <li>0x06 ERROR — S→C [1B error code][JSON message]</li>
 * </ul>
 *
 * Audio: 48 kHz mono, 480 samples per 10ms frame, float32 LE.
 * Seq counter: 0–1000, wraps at 1001. Debug/logging only — TCP guarantees ordering.
 * </p>
 */
public final class VcFrame {

    // ── Frame types ───────────────────────────────────────────────
    public static final byte TYPE_HANDSHAKE     = 0x01;
    public static final byte TYPE_HANDSHAKE_ACK = 0x02;
    public static final byte TYPE_AUDIO         = 0x03;
    public static final byte TYPE_CONTROL       = 0x04;
    public static final byte TYPE_CONTROL_ACK   = 0x05;
    public static final byte TYPE_ERROR         = 0x06;

    // ── Control codes ─────────────────────────────────────────────
    public static final byte CTRL_JOIN_ROOM    = 0x01;
    public static final byte CTRL_LEAVE_ROOM   = 0x02;
    public static final byte CTRL_MUTE         = 0x03;
    public static final byte CTRL_UNMUTE       = 0x04;
    public static final byte CTRL_LIST_ROOMS   = 0x05;
    public static final byte CTRL_CREATE_ROOM  = 0x06;
    public static final byte CTRL_PING         = 0x07;
    public static final byte CTRL_DISCONNECT   = 0x08;

    // ── Error codes ───────────────────────────────────────────────
    public static final byte ERR_PROTOCOL_MISMATCH = 0x01;
    public static final byte ERR_ROOM_FULL          = 0x02;
    public static final byte ERR_SERVER_FULL        = 0x03;
    public static final byte ERR_INVALID_STATE      = 0x04;
    public static final byte ERR_UNKNOWN_ROOM       = 0x05;

    // ── Audio constants ───────────────────────────────────────────
    /** Protocol v1 sample rate: 48 000 Hz. */
    public static final int SAMPLE_RATE = 48_000;
    /** Protocol v1 channel count: 1 (mono). */
    public static final int CHANNELS = 1;
    /** Protocol v1 frame size: 480 samples (10 ms at 48 kHz). */
    public static final int FRAME_SAMPLES = 480;
    /** Audio payload size in bytes: 480 × 4 = 1920. */
    public static final int AUDIO_PAYLOAD_BYTES = FRAME_SAMPLES * 4;
    /** Total audio frame size: 1 (type) + 2 (seq) + 1920 (payload) = 1923. */
    public static final int AUDIO_FRAME_BYTES = 1 + 2 + AUDIO_PAYLOAD_BYTES;

    /** Maximum sequence number before wrap. Seq goes 0–1000, wraps at 1001. */
    public static final int SEQ_WRAP = 1001;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private VcFrame() {}

    // ═════════════════════════════════════════════════════════════════════
    //  Encoding
    // ═════════════════════════════════════════════════════════════════════

    // ── HANDSHAKE ──────────────────────────────────────────────────

    /**
     * Encode a HANDSHAKE frame (C→S).
     *
     * @param nickname       client nickname
     * @param protocolVersion protocol version the client speaks
     * @return encoded frame bytes
     */
    public static byte[] encodeHandshake(String nickname, int protocolVersion) {
        String json = String.format(
                "{\"nickname\":\"%s\",\"protocolVersion\":%d}",
                escapeJson(nickname), protocolVersion);
        return wrapJson(TYPE_HANDSHAKE, json);
    }

    // ── HANDSHAKE_ACK ──────────────────────────────────────────────

    /**
     * Encode a HANDSHAKE_ACK frame (S→C).
     *
     * @param clientId   server-assigned client ID
     * @param sampleRate audio sample rate
     * @param channels   channel count
     * @param frameSize  samples per frame
     * @return encoded frame bytes
     */
    public static byte[] encodeHandshakeAck(String clientId, int sampleRate, int channels, int frameSize) {
        String json = String.format(
                "{\"clientId\":\"%s\",\"sampleRate\":%d,\"channels\":%d,\"frameSize\":%d}",
                escapeJson(clientId), sampleRate, channels, frameSize);
        return wrapJson(TYPE_HANDSHAKE_ACK, json);
    }

    // ── AUDIO ──────────────────────────────────────────────────────

    /**
     * Encode an AUDIO frame.
     *
     * @param seqNum  sequence number (0–1000, wraps at 1001)
     * @param samples float32 PCM samples (any size — frame is dynamic)
     * @return encoded frame bytes
     */
    public static byte[] encodeAudioFrame(int seqNum, float[] samples) {
        int payloadBytes = samples.length * 4;
        int totalBytes = 1 + 2 + payloadBytes; // type + seq + payload
        byte[] buf = new byte[totalBytes];
        ByteBuffer bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
        bb.put(TYPE_AUDIO);
        bb.putShort((short) (seqNum % SEQ_WRAP));
        for (float s : samples) {
            bb.putFloat(s);
        }
        return buf;
    }

    /**
     * Encode an AUDIO frame with a pre-allocated buffer.
     *
     * @param seqNum  sequence number
     * @param samples float32 PCM samples
     * @param target  pre-allocated buffer (must be ≥ 1+2+samples.length×4)
     * @return the number of bytes written
     */
    public static int encodeAudioFrame(int seqNum, float[] samples, byte[] target) {
        int payloadBytes = samples.length * 4;
        int totalBytes = 1 + 2 + payloadBytes;
        ByteBuffer bb = ByteBuffer.wrap(target).order(ByteOrder.LITTLE_ENDIAN);
        bb.put(TYPE_AUDIO);
        bb.putShort((short) (seqNum % SEQ_WRAP));
        for (float s : samples) {
            bb.putFloat(s);
        }
        return totalBytes;
    }

    // ── CONTROL ────────────────────────────────────────────────────

    /**
     * Encode a CONTROL frame (bidirectional).
     *
     * @param controlCode control code (CTRL_*)
     * @param jsonBody    JSON body as a string (may be "{}" for empty)
     * @return encoded frame bytes
     */
    public static byte[] encodeControl(byte controlCode, String jsonBody) {
        byte[] jsonBytes = jsonBody.getBytes(StandardCharsets.UTF_8);
        byte[] buf = new byte[1 + 1 + jsonBytes.length];
        buf[0] = TYPE_CONTROL;
        buf[1] = controlCode;
        System.arraycopy(jsonBytes, 0, buf, 2, jsonBytes.length);
        return buf;
    }

    // ── CONTROL_ACK ────────────────────────────────────────────────

    /**
     * Encode a CONTROL_ACK frame (S→C).
     *
     * @param controlCode the control code being acknowledged
     * @param success     true = ok (1), false = fail (0)
     * @param jsonBody    JSON body
     * @return encoded frame bytes
     */
    public static byte[] encodeControlAck(byte controlCode, boolean success, String jsonBody) {
        byte[] jsonBytes = jsonBody.getBytes(StandardCharsets.UTF_8);
        byte[] buf = new byte[1 + 1 + 1 + jsonBytes.length];
        buf[0] = TYPE_CONTROL_ACK;
        buf[1] = controlCode;
        buf[2] = (byte) (success ? 1 : 0);
        System.arraycopy(jsonBytes, 0, buf, 3, jsonBytes.length);
        return buf;
    }

    // ── ERROR ──────────────────────────────────────────────────────

    /**
     * Encode an ERROR frame (S→C).
     *
     * @param errorCode   error code (ERR_*)
     * @param jsonMessage JSON message string (e.g. {@code {"message":"..."}})
     * @return encoded frame bytes
     */
    public static byte[] encodeError(byte errorCode, String jsonMessage) {
        byte[] jsonBytes = jsonMessage.getBytes(StandardCharsets.UTF_8);
        byte[] buf = new byte[1 + 1 + jsonBytes.length];
        buf[0] = TYPE_ERROR;
        buf[1] = errorCode;
        System.arraycopy(jsonBytes, 0, buf, 2, jsonBytes.length);
        return buf;
    }

    // ═════════════════════════════════════════════════════════════════════
    //  Decoding
    // ═════════════════════════════════════════════════════════════════════

    /**
     * Get the frame type byte from a raw frame.
     *
     * @param frame raw frame bytes
     * @return frame type (TYPE_*)
     */
    public static byte getType(byte[] frame) {
        return frame[0];
    }

    // ── HANDSHAKE decode ───────────────────────────────────────────

    /**
     * Decode a HANDSHAKE frame.
     *
     * @param frame raw frame bytes (type must be TYPE_HANDSHAKE)
     * @return HandshakeData record
     */
    public static HandshakeData decodeHandshake(byte[] frame) {
        String json = extractJson(frame, 1);
        try {
            JsonNode node = MAPPER.readTree(json);
            String nickname = node.get("nickname").asText();
            int protocolVersion = node.get("protocolVersion").asInt();
            return new HandshakeData(nickname, protocolVersion);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid HANDSHAKE JSON", e);
        }
    }

    // ── HANDSHAKE_ACK decode ───────────────────────────────────────

    /**
     * Decode a HANDSHAKE_ACK frame.
     *
     * @param frame raw frame bytes
     * @return HandshakeAckData record
     */
    public static HandshakeAckData decodeHandshakeAck(byte[] frame) {
        String json = extractJson(frame, 1);
        try {
            JsonNode node = MAPPER.readTree(json);
            String clientId = node.get("clientId").asText();
            int sampleRate = node.get("sampleRate").asInt();
            int channels = node.get("channels").asInt();
            int frameSize = node.get("frameSize").asInt();
            return new HandshakeAckData(clientId, sampleRate, channels, frameSize);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid HANDSHAKE_ACK JSON", e);
        }
    }

    // ── AUDIO decode ───────────────────────────────────────────────

    /**
     * Extract the sequence number from an AUDIO frame.
     *
     * @param frame raw frame bytes (type must be TYPE_AUDIO)
     * @return sequence number (0–1000)
     */
    public static int extractSeqNum(byte[] frame) {
        return ByteBuffer.wrap(frame, 1, 2).order(ByteOrder.LITTLE_ENDIAN).getShort() & 0xFFFF;
    }

    /**
     * Extract the audio samples from an AUDIO frame.
     *
     * @param frame raw frame bytes
     * @return float[] of PCM samples
     */
    public static float[] extractSamples(byte[] frame) {
        int payloadLen = frame.length - 3; // 1 type + 2 seq
        int numSamples = payloadLen / 4;
        float[] samples = new float[numSamples];
        ByteBuffer.wrap(frame, 3, payloadLen).order(ByteOrder.LITTLE_ENDIAN)
                .asFloatBuffer().get(samples);
        return samples;
    }

    // ── CONTROL decode ─────────────────────────────────────────────

    /**
     * Decode a CONTROL frame.
     *
     * @param frame raw frame bytes
     * @return ControlData record
     */
    public static ControlData decodeControl(byte[] frame) {
        byte controlCode = frame[1];
        String json = extractJson(frame, 2);
        return new ControlData(controlCode, json);
    }

    // ── CONTROL_ACK decode ─────────────────────────────────────────

    /**
     * Decode a CONTROL_ACK frame.
     *
     * @param frame raw frame bytes
     * @return ControlAckData record
     */
    public static ControlAckData decodeControlAck(byte[] frame) {
        byte controlCode = frame[1];
        boolean success = frame[2] != 0;
        String json = extractJson(frame, 3);
        return new ControlAckData(controlCode, success, json);
    }

    // ── ERROR decode ───────────────────────────────────────────────

    /**
     * Decode an ERROR frame.
     *
     * @param frame raw frame bytes
     * @return ErrorData record
     */
    public static ErrorData decodeError(byte[] frame) {
        byte errorCode = frame[1];
        String json = extractJson(frame, 2);
        return new ErrorData(errorCode, json);
    }

    // ═════════════════════════════════════════════════════════════════════
    //  Data records
    // ═════════════════════════════════════════════════════════════════════

    public record HandshakeData(String nickname, int protocolVersion) {}

    public record HandshakeAckData(String clientId, int sampleRate, int channels, int frameSize) {}

    public record ControlData(byte controlCode, String jsonBody) {}

    public record ControlAckData(byte controlCode, boolean success, String jsonBody) {}

    public record ErrorData(byte errorCode, String jsonMessage) {}

    // ═════════════════════════════════════════════════════════════════════
    //  Helpers
    // ═════════════════════════════════════════════════════════════════════

    private static byte[] wrapJson(byte type, String json) {
        byte[] jsonBytes = json.getBytes(StandardCharsets.UTF_8);
        byte[] buf = new byte[1 + jsonBytes.length];
        buf[0] = type;
        System.arraycopy(jsonBytes, 0, buf, 1, jsonBytes.length);
        return buf;
    }

    private static String extractJson(byte[] frame, int offset) {
        return new String(frame, offset, frame.length - offset, StandardCharsets.UTF_8);
    }

    /**
     * Minimal JSON string escaper for inline JSON construction.
     */
    private static String escapeJson(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}