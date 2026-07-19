# ADR 15: Persistable Effect Chain Configuration

## Status
Accepted

## Context
Operators need to save and recall effect chain configurations. A preset should capture the full state of the pipeline — not just volume and mute, but the entire effect chain: which effects are present, their order, all parameters, bypass states, mix levels, and trim filter settings.

## Decision
Effect chain configurations are persisted as **presets** via the `Preset` entity, stored in H2. The preset system is designed to eventually capture full chain state, though the current implementation stores only volume and mute as a first step.

## Consequences
- `Preset` entity: `id` (hex-8), `name`, `volume`, `muted`, plus deprecated fields (`effectMix`, `delayTimeMs`, `feedback`, `effectOn`, `bypass`) carried over from an earlier simpler model
- REST API: `GET /api/presets` (list all), `POST /api/presets` (save current state with a name), `POST /api/presets/{id}/apply` (load and apply), `POST /api/presets/{id}/delete`
- Save captures the current volume and mute state from the pipeline
- Apply sets volume and mute on the pipeline
- The preset system is intentionally minimal now — full chain serialization (effect types, order, parameters, bypass/mix/trim state) is a planned extension
- Presets use hex-8 IDs (ADR 5) for compact, human-readable references
- The Pipeline UI provides save/load/apply controls in the effect chain toolbar
