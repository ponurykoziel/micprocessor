# ADR 20: WebSocket as First Transport Implementation

## Status
Accepted

## Context
The transport layer (ADR 19) needs its first concrete implementation. The project already uses `quarkus-websockets` for the existing `WebAudioSocket`. The client side needs a WebSocket client that works on Java 17 without adding extra dependencies.

## Decision
Use **WebSocket** as the first transport implementation, with different libraries for server and client:

### Server side
- **Quarkus `@ServerEndpoint`** on the main Quarkus HTTP port (8080). No separate port binding.
- `WebSocketVcServerEndpoint` accepts connections, creates `WebSocketVcServerTransport` wrapping the `jakarta.websocket.Session`, and hands it to `VcServer.onConnect()`.
- **Binary messages only** — not text. WebSocket binary mode for all frame transport.
- `WebSocketVcServerTransport` implements `VcServerTransport` by wrapping `Session`.

### Client side
- **`java.net.http.WebSocket`** — Java native, available since Java 11. No extra dependency required.
- `WebSocketVcTransport` implements `VcTransport` by wrapping `java.net.http.WebSocket`.
- Connection parameters (server host) come from `VcClientConfig`.

### No server port configuration
- `VcServerConfig` does **not** include a port field. The WebSocket endpoint runs on the main Quarkus HTTP port, same as the existing `WebAudioSocket` at `/ws/audio`.
- The VC WebSocket endpoint path (e.g. `/ws/vc`) is a code-level constant, not a config property.

### Alternative: UDP
A future UDP transport would be lower latency but introduces complications: packet loss, out-of-order delivery, and no guaranteed delivery. Unlike WebSocket over TCP, UDP would require verifying traffic data sequence IDs — the 2-byte seq counter in AUDIO frames (ADR 18) would become functional rather than debug-only, needing active comparison logic for reordering and gap detection. WebSocket over TCP avoids all of this for v1.

## Consequences
- No additional Maven dependencies for WebSocket client — `java.net.http` is in the JDK.
- Server reuses existing Quarkus WebSocket infrastructure — no separate server bootstrap.
- `VcServerConfig` fields: `maxClients`, `maxClientsPerRoom`, `protocolVersion` — no `port`.
- `application.properties` does not include `micprocessor.vc.server.port`.
- Future transports (UDP, TCP) can be added without touching server or client VC logic.