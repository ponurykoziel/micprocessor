# ADR 15: Persistable Effect Chain Configuration

## Status
Accepted

## Context
Operators need to save and recall effect chain configurations. A preset should capture the full state of the pipeline — the entire effect chain: which effects are present, their order, all parameters, bypass states, mix levels, and trim filter settings.

## Decision
Effect chain configurations are persisted as **presets** via the `Preset` entity, stored in H2. The full chain state is serialized to JSON and stored in a `chainJson` TEXT column.

## Consequences
- `Preset` entity: `id` (hex-8), `name`, `volume`, `muted`, `chainJson` (TEXT column containing JSON-serialized effect chain), plus deprecated fields (`effectMix`, `delayTimeMs`, `feedback`, `effectOn`, `bypass`) kept for Hibernate schema compatibility
- `EffectSnapshot` record captures one effect's full state: `type`, `bypassed`, `mix`, `params` (Map), `trimBypassed`, `trimParams` (Map). Lives in the `audio` package with no Jackson dependency
- `AudioPipeline` interface exposes `getChainSnapshot()` and `loadChainSnapshot(List<EffectSnapshot>)` — all three implementations (`PluggableAudioPipeline`, `RealAudioPipeline`, `MockAudioPipeline`) share the same logic
- `EffectChain.clear()` empties the chain atomically before loading a snapshot
- Save: `PresetResource.save()` calls `pipeline.getChainSnapshot()`, serializes to JSON via Jackson `ObjectMapper`, stores in `chainJson`
- Apply: `PresetResource.apply()` deserializes `chainJson`, calls `pipeline.loadChainSnapshot()`, then sets volume and mute
- Old presets (null `chainJson`) are handled gracefully — they only set volume/mute, leaving the current chain intact
- REST API unchanged: `POST /api/presets` (save), `POST /api/presets/{id}/apply` (load), `POST /api/presets/{id}/delete`
- Presets use hex-8 IDs (ADR 5) for compact, human-readable references
- The Pipeline UI provides save/load/apply controls in the effect chain toolbar
