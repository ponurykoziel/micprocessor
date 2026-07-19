# ADR 13: Device-Agnostic Audio I/O

## Status
Accepted

## Context
MicProcessor's audio pipeline needs to read from an input device and write to an output device. The JVM provides `javax.sound.sampled` for this, but the effect chain and pipeline logic should not be coupled to a specific audio backend. This enables testing without hardware, future portability to Web Audio or file-based processing, and clean separation of concerns.

## Decision
Define **`AudioSource`** and **`AudioSink`** as platform-agnostic interfaces. The effect chain and pipeline operate exclusively on `float[]` buffers with no knowledge of the underlying I/O mechanism.

## Consequences
- `AudioSource` interface: `open(format)`, `start()`, `stop()`, `close()`, `read(float[] buffer) → int`, `getFormat()`, `getName()`
- `AudioSink` interface: `open(format)`, `start()`, `stop()`, `close()`, `write(float[] buffer, int count)`, `getName()`
- JVM implementations (`JvmAudioSource`, `JvmAudioSink`) wrap `TargetDataLine` and `SourceDataLine` respectively, converting byte buffers to/from `float[]`
- `JvmDeviceLister` enumerates available input and output devices via `javax.sound.sampled.AudioSystem`
- `PluggableAudioPipeline` accepts any `AudioSource`/`AudioSink` pair — they can be set via constructor or setters for late binding
- The effect chain (`EffectChain`) has zero imports from `javax.sound.sampled` — it is fully portable
- `MockAudioPipeline` implements the `AudioPipeline` interface directly (not via source/sink) for simplicity, but the architecture allows a mock source/sink pair if needed
- `AudioFormatSpec` is a simple record (sample rate, bit depth, channels, signedness, endianness) with a `cdQuality()` factory — no dependency on `javax.sound.sampled.AudioFormat`
