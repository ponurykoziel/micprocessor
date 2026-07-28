# ADR 18: Protocol v1 — Binary Frame Format

## Status
Accepted

## Context
Voice chat (ADR 7) needs a wire protocol between client and server. The protocol must define audio format, frame structure, handshake, control messages, and error reporting. It must be binary for efficiency (float32 PCM audio) and extensible for future versions.

## Decision
Define **Protocol v1** as a binary protocol with the following characteristics:

### Audio format
- 48kHz, 1 channel (mono), 480 samples per frame (10ms), float32 little-endian.
- Audio payload: 480 × 4 = 1920 bytes.
- Sampling rate is defined by protocol version, not negotiated per-client. Clients resample if hardware differs.

### Frame format
All multi-byte values little-endian. `[1B type][payload]`.

| Type | Code | Direction | Payload |
|---|---|---|---|
| HANDSHAKE | 0x01 | C→S | JSON `{nickname, protocolVersion}` |
| HANDSHAKE_ACK | 0x02 | S→C | JSON `{clientId, sampleRate, channels, frameSize}` |
| AUDIO | 0x03 | bidir | `[2B uint16 seq][480×4B float32 PCM]` — total 1922B |
| CONTROL | 0x04 | bidir | `[1B control code][JSON body]` |
| CONTROL_ACK | 0x05 | S→C | `[1B control code][1B status 0=fail/1=ok][JSON body]` |
| ERROR | 0x06 | S→C | `[1B error code][JSON message]` |

### Sequence numbers
- 2-byte uint16, range 0–1000, wraps at 1001.
- For debugging/logging only — no comparison logic. TCP guarantees ordering.
- `AtomicInteger` on client side.

### Control codes
| Code | Name | Body | ACK |
|---|---|---|---|
| 0x01 | JOIN_ROOM | `{roomId}` | `{roomId, participants:[nicks]}` |
| 0x02 | LEAVE_ROOM | `{}` | `{}` |
| 0x03 | MUTE | `{}` | `{}` |
| 0x04 | UNMUTE | `{}` | `{}` |
| 0x05 | LIST_ROOMS | `{}` | `{rooms:[{id,name,clients}]}` |
| 0x06 | CREATE_ROOM | `{name}` | `{roomId}` |
| 0x07 | PING | `{}` | `{serverTime:long}` |
| 0x08 | DISCONNECT | `{}` | server closes transport |

### Error codes
| Code | Name |
|---|---|
| 0x01 | PROTOCOL_MISMATCH |
| 0x02 | ROOM_FULL |
| 0x03 | SERVER_FULL |
| 0x04 | INVALID_STATE |
| 0x05 | UNKNOWN_ROOM |

### Handshake flow
1. Client connects via transport.
2. Client sends HANDSHAKE `{nickname, protocolVersion}`.
3. Server validates, assigns clientId, responds HANDSHAKE_ACK `{clientId, sampleRate, channels, frameSize}`.
4. Client sends CONTROL (LIST_ROOMS / CREATE_ROOM / JOIN_ROOM).
5. Server responds CONTROL_ACK.
6. AUDIO frames flow bidirectionally — client sends every 10ms, server sends mix-minus every 10ms.
7. Client writes to jitter buffer, reads for playback every 10ms.

## Consequences
- Protocol version is fixed per version — no per-client negotiation. Future versions may change sample rate, channels, or frame size.
- Server config holds `protocolVersion` to validate client handshakes. Code may support multiple protocols over time.
- Binary format requires a frame codec (`VcFrame`) for encode/decode of all 6 frame types.
- JSON payloads within binary frames use Jackson for serialization.
- No compression — raw float32 PCM. 1920 bytes per audio frame, ~192KB/s per client direction.