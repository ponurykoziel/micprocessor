# ADR 14: Windowed Metering with Lazy Snapshots

## Status
Accepted

## Context
The pipeline UI needs real-time level meters (peak, RMS, LUFS) and clipping indicators for both input and output. Computing these on every status poll would burden the audio thread. The meters must be cheap enough to run inline with audio processing and must not allocate memory in the hot path.

## Decision
Use a **windowed accumulation + lazy snapshot** pattern. `MeterEngine` accumulates peak, RMS, and LUFS over ~500ms windows in the audio thread. A separate `snapshot()` call (also from the audio thread, on a timer) latches the computed values. The status API reads the latched values — no computation on the polling path.

## Consequences
- `MeterEngine.feed(float[] samples, int count)` is called from the audio processing loop for every buffer. It tracks: max absolute sample (peak), sum of squares (RMS), and a clipping flag (any sample > 1.0). No allocations — just float/double arithmetic
- `MeterEngine.snapshot()` is called every ~500ms (based on sample count). It computes dB values from the accumulated window, latches them in volatile fields, and resets the accumulators
- The status endpoint (`GET /api/audio/status`) reads `getPeakDb()`, `getRmsDb()`, `getLufs()`, `isClipping()` — all simple volatile reads, safe from any thread
- LUFS is approximated as RMS (K-weighting omitted for potato safety — see ADR 12 zero-latency constraint)
- Two `MeterEngine` instances run: one pre-chain (input metering) and one post-chain (output metering)
- If no data has flowed (pipeline stopped), meters return `null` — the UI shows "—"
- `MeterEngine.reset()` clears all state, called on pipeline stop
