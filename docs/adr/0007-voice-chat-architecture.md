# ADR 7: Voice Chat — Server/Client Architecture and Audio Pipeline Integration

## Status
Accepted

## Context
MicProcessor is a singular-tenant live audio processor (ADR 3). Voice chat extends it with real-time multi-client audio — operators can talk to each other through rooms. The feature must be optional, self-contained, and integrate cleanly with the existing audio pipeline without coupling.

## Decision

### 1. Voice Chat as Server and/or Client
The application can run as a **voice chat server**, a **client**, or **both**:
- **Server**: accepts WebSocket connections, manages rooms, performs tick-based mix-minus mixing, broadcasts to participants
- **Client**: connects to a VC server (same instance or remote), captures mic, sends audio frames, receives mix-minus, plays back
- **Both**: server and client run simultaneously — the operator hosts a room and participates in it

### 2. Optional, Gated by Config
Voice chat is disabled by default (`micprocessor.vc.enabled=false`). When disabled, no VC beans are created, no tick scheduler runs, no WebSocket endpoint activates. The feature is invisible to the rest of the application.

### 3. Pluggable into Audio Lifecycle
Voice chat integrates with the existing `PluggableAudioPipeline` (ADR 13) as an alternative audio path:

- **Direct path (no VC)**: `AudioSource` → `EffectChain` → `AudioSink` — the existing pipeline, unchanged
- **VC path**: `AudioSource` → `VcClientSink` (sends to VC server) → server mixes → `VcClientSource` (receives mix-minus) → `AudioSink`

The pipeline selects the path based on device configuration. When VC is chosen as input or output, `VcClientSource` (implements `AudioSource`) and/or `VcClientSink` (implements `AudioSink`) are injected instead of JVM/Web Audio source/sink. The effect chain can still process audio on either path.

### 4. Self-Contained Package
All VC code lives in `com.example.micprocessor.vc` with sub-packages for protocol, transport, client, and server. No imports from the audio pipeline package except the `AudioSource`/`AudioSink` interfaces (for Step 10 integration).

## Consequences
- VC is a feature flag away — no impact on existing functionality when disabled
- Server and client can run independently or together on the same instance
- `VcClientSource` and `VcClientSink` are the only integration points with the audio pipeline
- The existing `PluggableAudioPipeline.start()` device selection logic extends to recognize VC as an input/output option
- VC WebSocket endpoint (`/ws/vc`) is separate from the existing Web Audio endpoint (`/ws/audio`, ADR 6)
- Detailed protocol, transport, mixing, and buffering decisions are documented in subsequent ADRs