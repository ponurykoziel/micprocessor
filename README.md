# MicProcessor

Your signal. Your chain. Your sound.

MicProcessor is a live audio processor — a JVM application that takes your microphone, runs it through a chain of effects, and sends it to your speakers. Zero latency. Full control.

The effect chain is a composite: add, remove, reorder, bypass, blend, trim. Fifteen effect types from gain and EQ to pitch shifting and twin compression. Every effect gets its own instance — three gains means three independent gain stages. The chain itself is an effect, so you can nest chains inside chains.

MicProcessor is built for a single operator who wants to shape their live audio without a DAW. No sessions, no tracks, no timeline. Just a pipeline and a chain.

## Quick Start

### 1. Build

```bash
mvn clean package
```

Requires Java 17 and Maven.

### 2. Configure

The app starts with sensible defaults. The only thing you may want to change is the admin password.

interface: `0.0.0.0`
port: `8080`
default credentials: `admin/admin`

Audio is enabled by default (`micprocessor.audio.enabled=true`). Set to `false` to run in mock mode — the UI works fully, meters show simulated values, but no actual audio flows. Useful for development or headless environments.

### 3. Run

```bash
./runner.sh
```

### 4. Use

The app listens on `http://localhost:8080` by default. UI is available at `/`.

- **Dashboard** (`/`) — pipeline status, effect count, live meters
- **Pipeline** (`/ui/pipeline`) — full effect chain editor with per-effect controls
- **Log** (`/ui/log`) — operational log for device I/O debugging

OpenAPI specs are available at `/q/swagger-ui`.

## Configuration

All settings live in `application.properties`. The notable ones:

| Property | Description |
|---|---|
| `micprocessor.audio.enabled` | `true` = real audio pipeline, `false` = mock (no hardware needed) |
| `micprocessor.auth.admin.username` / `.password` | Seeded admin user for the browser UI |
| `micprocessor.auth.seed-on-startup` | Whether to auto-create the admin user on first boot |
| `quarkus.http.port` | HTTP listen port |
| `quarkus.datasource.jdbc.url` | H2 database path (default: `./data/micprocessor`) |

## Authentication

Two parallel auth mechanisms:

- **Browser UI** — form login with session cookies (`micprocessor_session`, 24h timeout). The admin user is seeded on first boot.
- **API** — HTTP Basic auth. Accepts the same credentials as the browser UI.

API endpoints also accept the session cookie, so a browser session works for both UI and API calls.

## Architecture

### Audio Pipeline

```
Microphone  →  Effect Chain  →  Speakers
                  ↑
            (zero latency)
```

The pipeline is device-agnostic. `AudioSource` and `AudioSink` are interfaces — the JVM implementation wraps `javax.sound.sampled`, but the effect chain operates on plain `float[]` buffers with no knowledge of the underlying hardware. Swap in a file source, a Web Audio sink, or a mock for testing.

### Effect Chain

The chain is a **composite**: `EffectChain` implements `AudioEffect`, so chains can be nested. Effects are dynamically instantiated — adding "Gain" three times creates three independent `GainEffect` instances.

Every effect has three built-in concerns:

- **Bypass** — skip the effect entirely
- **Wet/dry mix** (0–100%) — blend between processed and original signal
- **Trim filter** — low cut (highpass) and high cut (lowpass) on the wet channel

All processing is **zero-latency**. No lookahead, no delay compensation, no FFT-based effects. The dry and wet signals are perfectly time-aligned. This is a hard constraint for live monitoring.

Fifteen effect types: Gain, EQ (8-band), Distortion (5 modes), Compressor, Limiter, Delay, Noise Gate, Phaser, Reverb, Chorus, Bitcrusher, Ring Modulator, Phase Inverter, Twin Compressor, Pitch Shifter.

### Metering

Input and output levels are metered independently. `MeterEngine` accumulates peak, RMS, and LUFS over ~500ms windows in the audio thread. Snapshots are latched for the status API — no per-request computation, no greedy polling burden on the audio path. Clipping detection on both input and output.

### Presets

Save and recall pipeline configurations. Currently captures volume and mute state. Full effect chain serialization (effect types, order, all parameters, bypass/mix/trim state) is planned.

### Logging

In-memory operational log (500 entries, ring buffer). Pollable via `?since=` for incremental updates. Used primarily for device I/O debugging — the browser JS posts entries for user actions, and the server posts entries for backend events.

## API

All `/api/*` endpoints require authentication.

### Audio (`/api/audio`)

| Endpoint | Description |
|---|---|
| `GET /api/audio/status` | Pipeline status, volume, mute, meters, effect states |
| `GET /api/audio/devices` | List available input and output devices |
| `POST /api/audio/start` | Start pipeline with selected input/output devices |
| `POST /api/audio/stop` | Stop pipeline |
| `POST /api/audio/volume` | Set master volume (0–200%) |
| `POST /api/audio/mute` | Toggle mute |
| `GET /api/audio/chain` | Get full effect chain with all parameters |
| `POST /api/audio/chain/add` | Add an effect by type |
| `POST /api/audio/chain/remove` | Remove an effect by ID |
| `POST /api/audio/chain/reorder` | Reorder effects (JSON array of IDs) |
| `POST /api/audio/effects/{id}` | Set effect parameters |
| `POST /api/audio/effects/{id}/bypass` | Toggle effect bypass |
| `POST /api/audio/effects/{id}/trim` | Set trim filter parameters |

### Presets (`/api/presets`)

| Endpoint | Description |
|---|---|
| `GET /api/presets` | List all presets |
| `POST /api/presets` | Save current state as a named preset |
| `POST /api/presets/{id}/apply` | Load and apply a preset |
| `POST /api/presets/{id}/delete` | Delete a preset |

### Log (`/api/log`)

| Endpoint | Description |
|---|---|
| `GET /api/log` | Get all log entries, or `?since=N` for incremental poll |
| `POST /api/log` | Append a log entry (`message`, optional `color`) |
| `POST /api/log/clear` | Clear all log entries |

## Design Philosophy

MicProcessor is a **singular-tenant** application. It assumes one operator. No multi-user scaling, no session management complexity, no tenant isolation.

The effect chain is the heart of the application. Everything else — the UI, the API, the presets, the logging — exists to serve the chain. The server stays lean: effect rendering happens client-side in JavaScript, keeping the JVM focused on audio processing.

Zero latency is non-negotiable. Every architectural decision about the effect chain flows from this constraint. No FFT, no lookahead, no linear-phase filters. One-pole filters, time-domain effects, and simple arithmetic only.

## License

MIT — do whatever you want, just keep the copyright notice. See [LICENSE](LICENSE).
