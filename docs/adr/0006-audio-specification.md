# ADR 6: Audio Specification — Backend, Format, and Browser Transport

## Status
Accepted

## Context
MicProcessor is a live audio processor. Three foundational audio decisions were made early but never documented: which JVM audio API to use, what format to standardize on, and how to stream audio to/from the browser.

## Decisions

### 1. javax.sound.sampled as Audio Backend
Use Java's built-in `javax.sound.sampled` API for hardware audio I/O.

**Alternatives considered:**
- **PortAudio via JNA** — cross-platform, lower latency, but adds native dependency and JNA overhead
- **ASIO** — professional low-latency, Windows-only, requires native bindings
- **JavaFX Audio** — limited, not designed for low-latency streaming

**Rationale:** Zero external dependencies, available on all JVM targets, sufficient for a singular-tenant operator tool (ADR 3). Latency is acceptable for monitoring purposes. The API provides `TargetDataLine` (input) and `SourceDataLine` (output) with mixer enumeration for device selection.

### 2. CD-Quality Audio Format
Standardize on **CD-quality**: 44100 Hz, 16-bit, 2 channels (stereo), signed, little-endian.

- `AudioFormatSpec.cdQuality()` factory encodes this as the canonical format
- All JVM audio I/O uses this format — no per-device negotiation
- Internal processing uses `float[]` buffers (normalized -1.0 to 1.0); conversion to/from 16-bit PCM happens at the source/sink boundary
- Effects operate on float arrays — the 16-bit format is a transport concern, not a processing concern

### 3. WebSocket Binary Transport for Browser Audio
Stream audio between browser and server via **WebSocket in binary mode**, carrying raw float32 PCM.

- Endpoint: `/ws/audio` (Quarkus `@ServerEndpoint`, reuses `quarkus-websockets` extension)
- Protocol: first message is JSON handshake `{"sampleRate":44100,"channels":1,"direction":"input"|"output"|"both"}`, server responds with JSON ack, then all subsequent messages are binary float32 frames
- Browser capture: `getUserMedia()` → `AudioContext` → `AudioWorklet` (preferred) or `ScriptProcessorNode` (fallback) → float32 serialization → WebSocket send
- Browser playback: WebSocket binary → `Float32Array` → `AudioContext` output
- No compression — raw PCM for zero latency
- No WebRTC — unnecessary complexity for single-operator local network

**Alternatives considered:**
- **WebRTC** — full media pipeline, STUN/TURN, overkill for single operator on LAN
- **HTTP chunked streaming** — unidirectional, higher overhead, not suitable for bidirectional real-time
- **Server-Sent Events + POST** — same issues, plus higher latency

## Consequences
- `JvmAudioSource` / `JvmAudioSink` wrap `TargetDataLine` / `SourceDataLine` with byte↔float conversion
- `WebAudioSource` / `WebAudioSink` wrap WebSocket sessions with ring-buffered float32 I/O
- `PluggableAudioPipeline` accepts any `AudioSource`/`AudioSink` pair (ADR 13) — JVM, Web, or future backends
- Browser audio is mono (1 channel) over WebSocket even though JVM path is stereo — browser downsamples to mono for bandwidth
- `AudioFormatSpec` is a simple record with no dependency on `javax.sound.sampled.AudioFormat` — the audio package stays portable (ADR 11)
- Effect chain never sees raw bytes — it processes `float[]` exclusively (ADR 12)