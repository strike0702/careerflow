# ADR-021: Deployment Targets and Hybrid Tunneling

**Status:** Accepted  
**Date:** 2026-08

## Context

CareerFlow needs a **portfolio-grade deployment** on free-tier cloud services while preserving the full microservice topology (8 Spring Boot apps, Clerk, Kafka, Redis, 7 PostgreSQL databases).

Constraints:

- **Render free tier** supports limited web services (~4), not 8 microservices.
- **Vercel** hosts the React SPA; build-time `VITE_*` env vars require a public API and IdP URL.
- **Neon** provides serverless Postgres; JDBC URL conversion required.
- **Upstash** provides serverless Redis with TLS (`rediss://`) for copilot guardrails ([ADR-013](./ADR-013-redis-distributed-copilot-guardrails.md)).
- **Kafka** ([ADR-009](./ADR-009-kafka-event-driven-architecture.md)) connects Render `application-service` (outbox publisher) to local `notification-service` (consumer) in hybrid mode.

Alternatives considered:

| Option | Verdict |
|--------|---------|
| All 8 services on Render paid tier | Rejected for portfolio cost |
| Monolith on Render | Rejected — contradicts microservice demo goals |
| Hosted IdP (Clerk) | Accepted — see [ADR-022](./ADR-022-clerk-as-identity-provider.md) |
| Managed Kafka (Confluent / Upstash Kafka) | Rejected for portfolio — local Kafka sufficient |
| Drop resume/interview/notification routes in cloud | Rejected — incomplete demo |
| **Hybrid: 4 services cloud + local deferred + tunnels** | **Accepted** |

## Decision

1. **Cloud stack**
   - Frontend: **Vercel**
   - Backend (4 services): **Render** — api-gateway, user-service, application-service, copilot-service
   - Database (cloud services): **Neon** (JDBC URLs per service DB)
   - Copilot guardrails: **Upstash Redis** via `REDIS_URL`

2. **Local deferred services** (developer machine + docker compose)
   - resume-service, interview-service, notification-service, Kafka
   - Local Postgres databases for deferred services (docker compose)

3. **Hybrid tunneling**
   - HTTP tunnels (ngrok or Cloudflare Tunnel) expose local resume, interview to Render
   - **TCP tunnel** exposes local Kafka `:9092` to Render `application-service`
   - Render env vars (`RESUME_SERVICE_URI`, etc.) point at tunnel URLs
   - Clerk is hosted — no IdP tunnel. Set `CLERK_ISSUER_URI` on Render and `VITE_CLERK_PUBLISHABLE_KEY` on Vercel.
   - `CAREERFLOW_EVENTS_KAFKA_ENABLED=false` on Render when Kafka tunnel is down (CRUD unaffected; outbox queues in Neon)

4. **CI/CD**
   - GitHub Actions: PR build/test (`ci.yml`), optional Redis tests, manual deploy workflows

5. **Local Kubernetes demo** (`/k8s`)
   - Full in-cluster stack via Kind — **orthogonal** to hybrid cloud path
   - Used for offline demos and manifest portfolio artifact

6. **Configuration**
   - `.env.example` templates per service with tunnel comments
   - `render.yaml` Blueprint for 4 Render services
   - `frontend/vercel.json` SPA rewrites
   - Shared `backend/Dockerfile` with `SERVICE` build arg

## Consequences

**Positive:**

- Demonstrates production patterns: externalized config, health probes, container builds, CI, hybrid integration
- Free-tier viable for portfolio
- Full domain (resume, interview, notifications) demoable with tunnels

**Negative:**

- Cloud demo requires developer laptop running + tunnels active
- Tunnel URL rotation (free ngrok) requires manual env updates
- Not production HA — explicitly portfolio scope
- Kafka over TCP tunnel adds latency and fragility

**Follow-up:**

- Managed Kafka or all services on cloud when tier allows
- Clerk redirect URI automation for Vercel preview deployments
