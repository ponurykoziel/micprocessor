# MicProcessor

Your signal. Your chain. Your sound.

MicProcessor is a live audio processor — a JVM application that takes your microphone, runs it through a chain of effects, and sends it to your speakers. 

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

### 3. Run

```bash
./runner.sh
```

### 4. Use

The app listens on `http://localhost:8080` by default. UI is available at `/`.

- **Dashboard** (`/`) — pipeline status, effect count, live meters
- **Pipeline** (`/ui/pipeline`) — full effect chain editor with per-effect controls
- **Presets** (`/ui/presets`) — table of saved presets with chain summaries, load and delete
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
```

The pipeline is device-agnostic. `AudioSource` and `AudioSink` are interfaces — the JVM implementation wraps `javax.sound.sampled`, but the effect chain operates on plain `float[]` buffers with no knowledge of the underlying hardware. Swap in a file source, a Web Audio sink, or a mock for testing.

Every device list (input and output) includes a **Web (browser)** option after all physical devices. This lets you mix and match: capture mic from the browser while outputting to hardware speakers, or use a hardware mic and send the processed signal to the browser. The Web Audio path uses the browser's `getUserMedia` / `AudioContext` APIs.

### Effect Chain

Effect chain is a single-track effect composite.

Every effect has three built-in concerns:

- **Bypass** — skip the effect entirely
- **Wet/dry mix** (0–100%) — blend between processed and original signal
- **Trim filter** — low cut (highpass) and high cut (lowpass) on the wet channel

All processing is **zero-latency**. No lookahead, no delay compensation, no FFT-based effects. The dry and wet signals are perfectly time-aligned. This is a hard constraint for live monitoring.

Fifteen effect types: Gain, EQ (8-band), Distortion (5 modes), Compressor, Limiter, Delay, Noise Gate, Phaser, Reverb, Chorus, Bitcrusher, Ring Modulator, Phase Inverter, Twin Compressor, Pitch Shifter.

Additionally, an effect chain can be used as an effect in another chain.

### Metering

Input and output levels for accumulated peak, RMS, and LUFS over ~500ms windows in the audio thread. No greedy polling burden on the audio path. Clipping detection on both input and output.
