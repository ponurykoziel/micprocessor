# ADR 1: Quarkus as Application Framework

## Status
Accepted

## Context
MicProcessor is a live audio processor that needs a JVM-based application framework. The primary criteria: dev-friendly, incorporates a moderate amount of business logic (presets, auth, logging) alongside a real-time audio pipeline.

## Decision
Use **Quarkus 3.15.1** as the application framework.

## Consequences
- Single fat JAR deployment via `quarkus-maven-plugin`
- Hibernate ORM Panache for simplified data access (presets, users)
- RESTEasy for JAX-RS endpoints (`/api/audio`, `/api/presets`, `/api/log`)
- CDI for dependency injection (pipeline, services, config)
- Elytron Security JDBC for form-based + basic authentication
- Native compilation path available (not currently used)
- `-parameters` compiler flag required for reflection-free REST parameter names
