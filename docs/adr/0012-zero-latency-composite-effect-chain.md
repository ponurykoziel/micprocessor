# ADR 12: Zero-Latency Composite Effect Chain

## Status
Accepted

## Context
MicProcessor's audio pipeline applies a configurable chain of effects to the live audio stream. The chain must support arbitrary composition, runtime reordering, and multiple instances of the same effect type. All processing must be zero-latency — the dry signal and wet signal are perfectly time-aligned, with no lookahead or delay compensation.

## Decision
Use a **composite pattern**: `EffectChain` implements `AudioEffect`, so chains can be nested. Every effect in the chain has three built-in concerns: **bypass**, **wet/dry mix** (0–100%), and a **trim filter** (low cut + high cut). Effects are **dynamically instantiated** — adding "Gain" three times creates three independent `GainEffect` instances, each with its own parameters and state.

## Rationale
- **Composite pattern** (`EffectChain implements AudioEffect`) means the chain is itself an effect — it can be nested inside other chains, and the pipeline treats it uniformly
- **Zero-latency** is a hard requirement for live audio monitoring. No effect may introduce delay between dry and wet paths. This rules out FFT-based effects, lookahead compressors, and linear-phase filters
- **Dynamic instantiation** (not singletons) allows multiple independent instances of the same effect type — e.g., a gain stage before and after a compressor, or two EQs at different points in the chain
- **Bypass, mix, and trim** are universal concerns that every effect needs. Baking them into the `AudioEffect` interface avoids per-effect boilerplate and ensures consistent UI

## Consequences
- `EffectChain` holds an ordered list of `Entry` objects, each with a unique auto-incrementing integer ID, a type tag string, and an `AudioEffect` instance
- Chain manipulation is exposed via REST: `POST /api/audio/chain/add` (with `type`), `POST /api/audio/chain/remove` (with `id`), `POST /api/audio/chain/reorder` (with JSON array of IDs)
- `EffectChain.createEffect(type)` is a factory switch over 15 effect types: gain, eq, distortion, compressor, limiter, delay, noisegate, phaser, reverb, chorus, bitcrusher, ringmod, phaseinvert, twincomp, pitchshift
- Sample rate is propagated through the chain via `setSampleRate()` — effects that depend on timing/frequency (delay, phaser, chorus, reverb, filters) recompute coefficients when the rate changes
- `TrimFilter` is a shared utility class providing one-pole low-cut (highpass) and high-cut (lowpass) filters. Each effect that wants trim filtering instantiates its own `TrimFilter` and runs the wet signal through it before the dry/wet blend
- The chain processes `float[]` buffers in-place: each non-bypassed effect's `process()` is called in order
- Thread safety: the entries list is replaced atomically on mutation; the audio thread sees a consistent snapshot via a volatile read
- The chain is platform-agnostic — it has no dependency on `javax.sound.sampled` or any specific audio backend
