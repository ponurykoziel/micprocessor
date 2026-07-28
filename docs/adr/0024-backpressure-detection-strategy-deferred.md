# ADR 24: Backpressure Detection — Strategy Deferred

## Status
Accepted

## Context
The server tick thread sends mix-minus AUDIO frames to each participant every 10ms via `VcServerTransport.send()`. If a client's network is slow or congested, `send()` may block or fail. Since the tick thread serves all rooms, a blocking send could stall mixing for everyone. A strategy for handling this is needed, but the best approach is not yet clear.

## Decision
For v1, **detect and log** backpressure conditions. The handling strategy is **explicitly deferred**.

### Detection requirements
- Detect when `send()` throws an exception (transport failure).
- Detect when `send()` blocks for longer than expected (timeout or slow client).
- Log the condition with enough detail to diagnose (client ID, room, duration, exception).

### What is NOT decided yet
- Whether to drop frames for slow clients (skip send, continue tick).
- Whether to close the connection for persistently slow clients.
- Whether to use async sends with a queue depth limit.
- Whether to move sends off the tick thread.

## Consequences
- The tick thread may still block on a slow client in v1 — this is a known limitation.
- Detection/logging provides data to choose the right strategy later.
- No frame dropping logic in v1 — all participants get every tick's mix.
- The `VcServerTransport.send()` interface should be designed to allow both sync and async implementations in the future.
- A future ADR will be created when the strategy is decided.