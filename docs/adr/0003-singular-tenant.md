# ADR 3: Singular Tenant Architecture

## Status
Accepted

## Context
MicProcessor is a live audio processor designed for a single operator. It is not intended to serve multiple users simultaneously or scale to agentic swarms.

## Decision
**Singular tenant** — the application assumes a single human operator. No tenant isolation, no multi-user scaling concerns.

## Consequences
- H2 file-based database is sufficient — no need for a multi-tenant DB or connection pooling at scale
- Admin auto-seed on startup (`AuthStartupBean`) creates a single admin user; additional users are incidental
- No tenant-ID columns, no row-level security, no tenant-aware queries
- Simplifies the entire stack: auth, data model, deployment
