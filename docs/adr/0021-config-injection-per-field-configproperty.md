# ADR 21: Config Injection via Per-Field @ConfigProperty with DTO Separation

## Status
Accepted

## Context
Voice chat configuration (ADR 7) is split into client and server settings, read from `application.properties` under `micprocessor.vc.client.*` and `micprocessor.vc.server.*`. Quarkus offers two config binding approaches: `@ConfigProperties` (class-level binding) and `@ConfigProperty` (per-field injection). The project needs a consistent approach that is explicit and easy to maintain, while keeping the door open to abandon `application.properties` as a config source entirely.

## Decision
Use **per-field `@ConfigProperty` injection** in CDI config beans, **not `@ConfigProperties`**. Pack all config into **DTOs** so the config source can be swapped without touching VC logic.

### Structure
Each config area has two classes:

1. **POJO domain object (DTO)** — plain Java bean with getters/setters, no CDI annotations. Can be serialized to JSON, passed to constructors, used in tests. This is what VC logic consumes.
   - `VcClientSetup` — `serverHost` (String), `protocolVersion` (int), `nickname` (String)
   - `VcServerSetup` — `maxClients` (int), `maxClientsPerRoom` (int), `protocolVersion` (int)

2. **CDI config bean** — `@ApplicationScoped`, injects config per field via `@ConfigProperty`, builds and exposes the DTO.
   - `VcClientConfig` — reads from `micprocessor.vc.client.*`
   - `VcServerConfig` — reads from `micprocessor.vc.server.*`

### VcServerConfig fields
- `maxClients` — server-wide client limit (`micprocessor.vc.server.max-clients`, default 32)
- `maxClientsPerRoom` — per-room client limit (`micprocessor.vc.server.max-clients-per-room`)
- `protocolVersion` — protocol version the server validates against (`micprocessor.vc.server.protocol-version`, default 1)
- **No `port` field** — see ADR 20.

### VcClientConfig fields
- `serverHost` — VC server host (`micprocessor.vc.client.server-host`, default `localhost`)
- `protocolVersion` — protocol version the client sends in handshake (`micprocessor.vc.client.protocol-version`, default 1)
- `nickname` — client display name (`micprocessor.vc.client.nickname`, default `anonymous`)

## Consequences
- Config beans are explicit — each field is individually annotated with its property name and default value.
- DTOs are testable without CDI — construct directly with constructor arguments.
- VC logic depends only on DTOs (`VcClientSetup`, `VcServerSetup`), never on CDI config beans or `@ConfigProperty` annotations.
- Config source can be abandoned and replaced (e.g. DB-backed, file-backed, API-driven) by replacing only the CDI config beans — VC logic stays untouched.
- `maxClientsPerRoom` must be added to `VcServerConfig`, `VcServerSetup`, and `application.properties` (currently missing).
- `port` field must be removed from existing `VcServerConfig` and `VcServerSetup` (currently present).
- `micprocessor.vc.server.port` must be removed from `application.properties` (currently present).