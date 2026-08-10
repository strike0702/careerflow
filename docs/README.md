# CareerFlow Documentation

Documentation reflects the **implemented system** (Phases 1–8). For future work, see [roadmap.md](./roadmap.md) and [technical-debt.md](./technical-debt.md).

Last updated: August 2026

---

## Start here

| If you are… | Read |
|-------------|------|
| **New developer** — run locally | [setup-guide.md](./setup-guide.md) → [local-development.md](./local-development.md) |
| **Deploying the portfolio demo** | [deployment.md](./deployment.md) |
| **Reviewing architecture** | [architecture.md](./architecture.md) → [decisions/](./decisions/) |
| **Integrating with APIs** | [api-overview.md](./api-overview.md) + [`bruno/`](../bruno/) |
| **Checking what's built** | [project-status.md](./project-status.md) |
| **Finding deferred work** | [technical-debt.md](./technical-debt.md) |

---

## Document catalog

| Document | Purpose |
|----------|---------|
| [setup-guide.md](./setup-guide.md) | Docker, Clerk, all services, frontend, Bruno |
| [local-development.md](./local-development.md) | Profiles, env vars, build/test commands |
| [deployment.md](./deployment.md) | Hybrid cloud (Vercel, Render, Neon, Upstash, tunnels) |
| [architecture.md](./architecture.md) | Services, security, DB ownership, events, hybrid deploy |
| [api-overview.md](./api-overview.md) | Implemented REST + Copilot SSE reference |
| [project-status.md](./project-status.md) | Phase checklist, APIs, tests, limitations |
| [roadmap.md](./roadmap.md) | Phased delivery history and follow-ups |
| [technical-debt.md](./technical-debt.md) | Intentionally deferred improvements |
| [conventions/constants.md](./conventions/constants.md) | Shared constants reference |
| [decisions/](./decisions/) | Architecture Decision Records (22 ADRs) |

---

## Architecture Decision Records

ADRs capture significant design choices. Read them when you need **why**, not just **what**.

| When | ADR |
|------|-----|
| Identity / auth | [ADR-022 Clerk](./decisions/ADR-022-clerk-as-identity-provider.md), [ADR-004 JWT ownership](./decisions/ADR-004-jwt-subject-as-ownership-boundary.md) |
| Service boundaries | [ADR-002 DB per service](./decisions/ADR-002-each-service-owns-database.md), [ADR-010 Resume/Interview](./decisions/ADR-010-resume-and-interview-bounded-contexts.md) |
| Events | [ADR-009 Kafka + outbox](./decisions/ADR-009-kafka-event-driven-architecture.md) |
| Copilot | [ADR-012](./decisions/ADR-012-ai-copilot-tool-calling-bounded-context.md) through [ADR-020 STT](./decisions/ADR-020-server-side-speech-to-text.md) |
| Cloud deploy | [ADR-021 Vercel/Render/Neon](./decisions/ADR-021-deployment-targets-vercel-render-neon-upstash.md) |

Full index: [decisions/](./decisions/)

---

## Screenshots

UI screenshots for the root README live under [assets/screenshots/](./assets/screenshots/). See [assets/screenshots/README.md](./assets/screenshots/README.md) for naming and sizing.

---

## Related

- Root overview: [../README.md](../README.md)
- API testing: [`bruno/`](../bruno/)
- Kubernetes local demo: [`k8s/`](../k8s/)
