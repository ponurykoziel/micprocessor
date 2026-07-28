# ADR 17: Tick-Based Server Mixing with Per-Client Mix-Minus and Triple Buffering

## Status
Accepted

## Context
MicProcessor's voice chat feature (ADR 7) needs a server-side mixing strategy. Multiple clients in a room send audio frames; each client must receive a mix of all other clients' audio (but not their own, to prevent echo/feedback). The mixing must happen at a fixed cadence to guarantee consistent latency, and must be safe under concurrent access from multiple message handler threads writing incoming frames while a tick thread reads and processes them.

## Decision
Use a **server tick-based per-room mixing model** with **per-client mix-minus** and **triple buffering**:

- **Tick scheduler**: a single `ScheduledExecutorService` fires every 10ms, calling `mixAndBroadcast()` on all rooms. Single thread for v1; scalable to per-room threads later.
- **Triple buffering per session**:
  - **Buffer 1** (accumulation): incoming client frames written here by message handler threads.
  - **Buffer 2** (processing): at each tick, Buffer 1 is swapped to Buffer 2 and Buffer 1 is reset. The server sums all participants' Buffer 2 frames.
  - **Buffer 3** (output): for each participant, compute mix-minus (sum minus own frame), hard clip to [-1.0, 1.0], write to Buffer 3, send via transport.
- **Late/missing frames** are treated as silence.
- **Muted participants** are skipped from the sum.
- **Hard clip** all output to [-1.0, 1.0]. No server-side audio processing beyond that — effect pipeline integration is deferred to next versions.

## Consequences
- Prevents echo/feedback — each client receives everyone except themselves.
- Fixed 10ms cadence gives predictable latency.
- Triple buffering avoids lock contention between message handler threads (write Buffer 1) and tick thread (read Buffer 2, write Buffer 3).
- Buffer swap must be an atomic pointer swap, not a copy.
- Single tick thread is a bottleneck for many rooms — noted as v1 limitation.
- No server-side effects in v1 — raw mix-minus only.