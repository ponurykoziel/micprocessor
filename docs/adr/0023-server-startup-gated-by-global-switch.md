# ADR 23: Server Startup Gated by Global Switch, Late Startup

## Status
Accepted

## Context
Voice chat (ADR 7) is an optional feature behind the `micprocessor.vc.enabled` flag. When disabled, no VC beans should be created and no tick scheduler should run. When enabled, the server must start only after the application is fully loaded — all other subsystems (database, security, audio pipeline) must be ready before the VC server begins accepting connections and running the tick scheduler.

## Decision
Gate VC server startup with a **global switch in app properties** and **late startup**:

### Gating
- `micprocessor.vc.enabled` (default: `false`) controls whether VC beans are created at all.
- If disabled, `VcServer` bean should not be created — no tick scheduler, no WebSocket endpoint activation.

### Startup timing
- Start **as late as possible** after the application is fully loaded.
- Use a **late startup event observer** (e.g. `@Observes StartupEvent` or equivalent Quarkus late-start event), **not `@PostConstruct`**.
- This ensures the database, security realm, audio pipeline, and all other subsystems are initialized before VC begins.

## Consequences
- `VcServer` is `@ApplicationScoped` but only activated when `micprocessor.vc.enabled=true`.
- The tick scheduler (`ScheduledExecutorService`) is started in the startup event handler, not in constructor or `@PostConstruct`.
- WebSocket endpoint may need conditional activation — either via CDI conditional bean creation or a runtime check in `onOpen()`.
- Clean shutdown: scheduler must be stopped on application shutdown.
- Pattern is consistent with existing `micprocessor.audio.enabled` gating (ADR 11).