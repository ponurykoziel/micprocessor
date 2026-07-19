# ADR 2: Thymeleaf Server-Side Rendering for UI

## Status
Accepted

## Context
MicProcessor needs a user-facing UI for the dashboard, pipeline control, and log viewer. The frontend doesn't require high flexibility — it's a structured audio processor control panel, not a rich interactive app. A monolithic approach avoids certain issues like CSRF that plague SPA+API architectures.

## Decision
Use **Thymeleaf 3.1** with server-side rendering for page shells. Effect chain controls are rendered client-side via JavaScript to keep the server focused on audio processing.

## Consequences
- 7 Thymeleaf HTML templates served from `MicProcessorPageResource`: `layout.html`, `dashboard.html`, `serverLive.html`, `log.html`, `login.html`, `login-failed.html`
- Form-based login with session cookies — no CSRF token gymnastics needed
- Thymeleaf is a mature framework with abundant examples, making it the most LLM-friendly choice for code generation and maintenance
- Template engine configured via `ThymeleafConfig` CDI producer, with `ClassLoaderTemplateResolver` loading from `/templates/`
- REST API (`/api/*`) remains a separate concern — UI and API are independent but co-located
- Effect chain tiles are built dynamically in JavaScript (`serverLive.html`) — the server serves static page shells and JSON, not per-effect HTML fragments
- No client-side routing, no build step for frontend assets
