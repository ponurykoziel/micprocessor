# ADR 5: Hex-8 Sequential ID System for Business Entities

## Status
Accepted

## Context
MicProcessor's entities (presets) need unique identifiers. The ID format should be compact, human-readable, and easy to reference in logs and the UI.

## Decision
Business entities (presets) use **globally unique, sequential 8-digit hexadecimal IDs** (e.g., `00000001`, `00000562`). Users remain on UUIDs.

## Rationale
- **8 hex digits** are short, visually distinct, and easy to copy/paste
- UUIDs are too long — they waste log space and are harder to distinguish at a glance
- Plain integers carry non-ID semantics (numerals, ordering) that could confuse interpretation
- Global sequential counter prevents collisions across entity types

## Consequences
- `IdProvider` scans the `preset` table on startup to find the highest existing hex-8 ID and resumes the counter
- If any non-hex-8 ID is found, the provider falls back to UUID mode
- `IdProviderHolder` bridges CDI into static entity factory methods (`Preset.create()`, etc.)
- Counter overflow at `0xFFFFFFFF` triggers UUID fallback — effectively never for singular tenant
- User entity remains UUID — it is not a business entity referenced in daily operation
