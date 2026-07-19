# ADR 16: In-Memory Operational Log

## Status
Accepted

## Context
MicProcessor needs a lightweight logging mechanism for operational events — device discovery, pipeline start/stop, effect changes, errors. This log is primarily for debugging audio device I/O issues and providing client-side operational feedback. It is not a replacement for server-side logging (JBoss Logging) but a complementary, browser-visible stream.

## Decision
Use an **in-memory ring buffer** (`LogService`) with a REST API for append and poll. Entries are kept up to a fixed maximum and can be queried incrementally via a `?since=` index parameter.

## Consequences
- `LogService` is an `@ApplicationScoped` CDI bean backed by a `CopyOnWriteArrayList`
- Maximum 500 entries; oldest entries are trimmed when the limit is exceeded
- Each entry has: `time` (Instant), `message` (String), `color` (CSS color string for UI display)
- REST API: `GET /api/log` (all entries or `?since=N` for incremental poll), `POST /api/log` (append with `message` and optional `color`), `POST /api/log/clear`
- The Log page (`/ui/log`) polls via `?since=` for live updates without re-fetching the entire history
- Used primarily for device I/O debugging — the browser JS posts log entries for user actions (effect added, preset saved, errors) and the server can also post entries for backend events
- Not persisted — logs are ephemeral and survive only for the lifetime of the JVM process
- Thread-safe for concurrent reads and writes via `CopyOnWriteArrayList`
