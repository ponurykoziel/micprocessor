# ADR 11: Audio Pipeline as a Self-Contained Library Package

## Status
Accepted

## Context
MicProcessor has two distinct concerns: a sound clip manager (CRUD UI + REST API) and a real-time audio processing pipeline (mic → effects → speakers). The audio pipeline uses `javax.sound.sampled` which requires native audio hardware — it cannot run in headless environments, CI, or during frontend development. The two concerns were tightly coupled: `AudioPipelineService` was injected directly into the REST resource, and the UI templates were gated behind an `audioEnabled` flag.

## Decision
Extract all audio code into a **self-contained `com.example.micprocessor.audio` package** with a clean interface boundary:

- **`AudioPipeline`** — interface defining the full contract: device enumeration, lifecycle (start/stop), parameter getters/setters, and a `getFormatDescription()` method that returns a human-readable string instead of exposing `javax.sound.sampled.AudioFormat`.
- **`RealAudioPipeline`** — the existing `javax.sound.sampled` implementation, moved into the package and implementing the interface. Zero dependencies on the rest of the application.
- **`MockAudioPipeline`** — a fake implementation that returns canned device lists, stores parameters in memory, and simulates start/stop. No audio hardware required.
- **`AudioPipelineProducer`** — a CDI `@Produces` method that selects `RealAudioPipeline` or `MockAudioPipeline` based on `micprocessor.audio.enabled`.

The `audio` package has **zero imports from outside itself** (except `org.jboss.logging`). It can be copied into any JVM project — a CLI tool, a different web framework, a test harness — and work without modification.

## Consequences
- `AudioPipelineResource` injects `AudioPipeline` (the interface) instead of a concrete class — no `isAudioEnabled()` checks, no 503 gating, no conditional logic
- `MicProcessorPageResource` no longer knows about audio at all — no `audioEnabled` flag, no conditional template rendering
- `layout.html` always shows "Web Mode" and "JVM Mode" nav links — the frontend is always fully wired
- The old `AudioPipelineService` class is deleted; all audio code lives under `com.example.micprocessor.audio`
- `audioDisabled.html` placeholder template is deleted — no longer needed
- When `micprocessor.audio.enabled=false` (the current default), the mock serves fake devices and the JVM Mode UI is fully interactive — sliders move, mute toggles, bypass toggles, status polls — just no actual audio flows
- Flipping to `true` swaps in the real pipeline with no code changes anywhere else
- The `audio` package can be developed and tested in isolation
