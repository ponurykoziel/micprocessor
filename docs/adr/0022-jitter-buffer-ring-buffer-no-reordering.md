# ADR 22: JitterBuffer — Ring Buffer, No Out-of-Order Handling

## Status
Accepted

## Context
The client-side playback loop reads audio frames every 10ms. Network jitter means frames may arrive in bursts or with gaps. A jitter buffer is needed to smooth out arrival timing. The transport is WebSocket over TCP, which guarantees in-order delivery — frames cannot arrive out of order.

## Decision
Implement `JitterBuffer` as a **simple ring buffer** with the following characteristics:

- **Capacity**: 3 frames (2–3 frames deep).
- **`write(float[] frame)`** — called on AUDIO frame arrival by the message handler thread. If full (overflow), drop the oldest frame.
- **`float[] read()`** — called every 10ms by the playback thread. If empty (gap), return silence (zero-filled array).
- **No sequence number comparison** — TCP guarantees ordering. The 2-byte seq counter in AUDIO frames (ADR 18) is for debugging/logging only.
- **Thread-safe** — message handler thread writes, playback thread reads. Synchronization required.

## Consequences
- Simple implementation — no seq tracking, no reordering logic, no sliding window.
- 30ms maximum buffering latency (3 frames × 10ms).
- Overflow drops oldest — recent data is prioritized over completeness.
- Gaps produce silence — no interpolation or packet loss concealment in v1.
- The original architecture description mentioned "out-of-order (drop)" handling — this is removed as unnecessary under TCP.