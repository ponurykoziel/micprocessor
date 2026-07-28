# 🎛️ Voice Chat v2 — Rich Audio Configuration

> **Goal:** Per-client and per-room audio control. Clients shape their own input and how they hear others. Admins own the room's postprocessing. Authentication gates access.

---

## 🎤 Per-Client Configuration

Clients configure their own audio before it hits the server, and configure how they hear each participant.

| Feature | Description |
|---------|-------------|
| Input effects | Client-side effect chain on own mic signal before sending (gain, gate, EQ, compression) |
| Per-client receive settings | Per-participant volume, mute, and tone controls — "I want Alice louder, Bob quieter" |
| Per-client send settings | Choose what to broadcast — mic, system audio, both, or none |
| Input device selection | Choose capture device, sample rate, channel config |
| Output device selection | Choose playback device, mix bus routing |

Per-client receive settings are **processed on the server side** — the server applies per-listener gains to the mix-minus before sending. This means the server needs a per-session profile of "how I want to hear each other participant."

---

## 🏛️ Admin Room Control

Admins create and manage rooms. Each room has server-side audio postprocessing applied to the mixed sum before broadcasting.

| Feature | Description |
|---------|-------------|
| Room creation | Admins create named rooms, set capacity, assign moderators |
| Room postprocessing | Server-side effect chain on the room mix — EQ, compression, limiter, noise gate on the summed audio |
| Per-room presets | Save/load room audio configurations |
| Room lifecycle | Create, archive, lock, delete rooms |
| Moderator roles | Admins can assign room moderators with limited control |

Room postprocessing runs **after** mix-minus computation, **before** per-client receive settings. Signal flow:

```
Client frames → Mix-minus per client → Room postprocessing → Per-client receive settings → Send
```

---

## 🔐 Authentication

| Feature | Description |
|---------|-------------|
| VC auth | Voice chat requires authenticated session — no anonymous connections |
| Integration | Reuses existing form-based auth (ADR 2) — WebSocket handshake validates session cookie |
| Admin gating | Room creation and postprocessing control require admin role |
| Client identity | Nickname derived from authenticated user, not self-declared |

---

## 📞 Room List & Phone Book

| Feature | Description |
|---------|-------------|
| Room list | Browseable list of available rooms — name, participant count, capacity, status |
| Phone book | Directory of known clients/users — name, status (online/offline/in-room), current room |
| Presence | Real-time presence indicators — who's online, who's in which room |
| Quick join | Click a user in phone book to see their room and join |

---

## 📋 Implementation Phases

| Phase | Description |
|-------|-------------|
| 1 | Authentication integration — session validation on WebSocket, identity from user entity |
| 2 | Per-client input configuration — client-side effect chain on capture path |
| 3 | Per-client receive settings — server-side per-listener gain profiles |
| 4 | Admin room management — create/lock/delete rooms, assign moderators |
| 5 | Room postprocessing — server-side effect chain on room mix |
| 6 | Room list UI — browse, search, join rooms |
| 7 | Phone book + presence — user directory, online status, current room |

---

## 🚧 Out of Scope (v2)

| Item | Why |
|------|-----|
| Client-side effect chain UI | Reuse existing effect grid from `serverLive.html` — may need adaptation |
| Recording / playback | Still deferred |
| Text chat | Still deferred |
| File sharing | Still deferred |
| Compression | Still raw PCM — bandwidth concern noted |
| Multi-room participation | One room per client at a time |
| Mobile optimization | Desktop-first, mobile later |