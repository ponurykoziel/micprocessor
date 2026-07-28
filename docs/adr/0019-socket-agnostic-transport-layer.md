# ADR 19: Socket-Agnostic Transport Layer

## Status
Accepted

## Context
Voice chat (ADR 7) needs a network transport for bidirectional binary communication between client and server. The first implementation will use WebSocket, but the VC logic (mixing, rooms, protocol) should not be coupled to a specific transport. Future implementations may use UDP or raw TCP.

## Decision
Define a **3-layer separation**:

1. **VC logic** — mixing, rooms, sessions, protocol handling. No knowledge of transport specifics.
2. **Frame codec** — binary framing (encode/decode frame types). Transport-agnostic.
3. **Transport** — pluggable interfaces, selected via CDI factory.

### Interfaces

**`VcTransport`** (client side):
- `connect()`
- `disconnect()`
- `send(byte[])`
- `onMessage(Consumer<byte[]>)`
- `isConnected()`

**`VcServerTransport`** (server side, per-connection):
- `send(byte[])`
- `close()`
- `onMessage(Consumer<byte[]>)`
- `onClose(Runnable)`
- `getRemoteAddress()`

**`VcTransportFactory`** — CDI factory, config-driven. Reads transport type from config (default: websocket). `@ApplicationScoped`, `@Produces VcTransport`.

## Consequences
- VC logic operates on `byte[]` frames and `VcTransport`/`VcServerTransport` interfaces — no WebSocket imports in mixing/room/session code.
- Adding a new transport (UDP, TCP) requires only new implementations of the interfaces and a factory update.
- Server-side transport instances are created by the WebSocket endpoint and handed to `VcServer.onConnect()`.
- Client-side transport is produced by the factory based on configuration.