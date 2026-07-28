# 🎙️ Voice Chat v1 — Milestone

> **Goal:** Minimal but functional voice chat — connect, join a room, talk, hear others.

---

## ✅ Done

| Step | Description |
|------|-------------|
| 1 | `VcFrame` — binary frame codec, all 6 frame types, audio helpers |
| 2 | `VcTransport` + `VcServerTransport` — transport interfaces |
| 3 | WebSocket transport impls (client + server), `@ServerEndpoint /ws/vc` |
| 4 | `JitterBuffer` — client ring buffer (capacity 3, thread-safe) |
| 4.5 | Config DTOs — `VcClientSetup`, `VcServerSetup` |
| 5 | `VcClientSession` — server per-connection state, triple-buffered frames |
| 6 | `VcRoom` — room state + tick-based mix-minus broadcast with hard clipping |
| 7 | `VcServer` — orchestrator, tick scheduler (10ms), heartbeat monitoring (30s) |
| 8 | `VcClient` — client orchestrator, jitter buffer, control ACK futures |
| 9 | `VcTransportFactory` — CDI `@Produces` factory |

## ⬜ Remaining

| Step | Description |
|------|-------------|
| 10 | **Pipeline integration** — `VcClientSource` (AudioSource) + `VcClientSink` (AudioSink) → `PluggableAudioPipeline` + `serverLive.html` UI |

---

## 🚧 Out of Scope (v1)

These are **not permanent exclusions** — just deferred to keep v1 focused.

| Item | Why deferred |
|------|-------------|
| Compression (Opus, etc.) | Raw float32 PCM for zero latency — ~192KB/s per direction |
| Encryption | Security via wss/TLS at transport layer, not in VC protocol |
| Recording | Server does not record or store audio |
| Text chat | No text messaging between clients |
| File sharing | No file transfer between clients |
| Server-side effects | No audio processing beyond hard clip to [-1.0, 1.0] |
| Effect chain integration | VC must be self-contained first — Step 10 is the bridge |
| Multi-client scaling | Single tick thread for v1, scalable to per-room threads later |
| Backpressure handling | Detect and log only — strategy deferred (ADR 24) |

---

## 📋 Pre-Release Checklist

- [ ] Compile and test VC code (Steps 1–9 written but unverified)
- [ ] Step 10 — pipeline integration
- [ ] ADR cleanup complete (VC ADRs merged into permanent numbering)
- [ ] Remove dead `templates/effects/` fragments (issue `0000060D`)
- [ ] Remove global ID provider (issue `00000C7E`)