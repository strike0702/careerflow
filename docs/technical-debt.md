# CareerFlow Technical Debt

This document tracks intentionally deferred work. Items here are known gaps—not oversights—and are prioritized in [roadmap.md](./roadmap.md).

---

## Deferred Improvements

### Shared Security Module — Resolved

**Was deferred:** Phase 1–2 used copy-paste `SecurityConfig` per service.

**Resolution:** `ClerkRoleConverter` extracted to `shared-common` during Clerk migration ([ADR-022](./decisions/ADR-022-clerk-as-identity-provider.md)).

---

### Clerk `azp` Claim Validation

**Why deferred:** Resource servers validate JWT signature, expiry, and issuer via `issuer-uri`. Clerk session tokens include an `azp` (authorized party) claim that should be checked against permitted frontend origins in production.

**Benefits:**

- Prevents token replay from unauthorized client origins

**Suggested phase:** Before production deploy beyond portfolio

---

### Method-Level Role Enforcement (`@PreAuthorize`)

**Why deferred:** Authentication (valid JWT) was prioritized over fine-grained authorization. `@EnableMethodSecurity` is configured but controllers lack `@PreAuthorize("hasRole('CANDIDATE')")`.

**Benefits:**

- Enforces Clerk roles at API level
- Prevents admin/candidate boundary violations

**Suggested phase:** Post Phase 3 — revisit with shared security module when more services exist

---

### Event Publishing / Kafka — Implemented (Phase 5)

Transactional outbox in Application Service publishes to `careerflow.application.events`. See [ADR-009](./decisions/ADR-009-kafka-event-driven-architecture.md).

**Remaining:**

- Avro + Confluent Schema Registry
- Analytics/event replication pipeline

---

### Notification Service — Partially Implemented (Phase 5)

Stub consumer logs would-notify messages. No public REST API, no email/SMS.

**Remaining:**

- SMTP/Mailhog integration
- In-app notification inbox + gateway route
- User email enrichment via User Service (async)

---

### Resume Service — Resolved (Phase 6)

**Resolution:** Resume Service on `:8082` with CRUD, primary flag, parse status metadata, and Kafka outbox. Application Service validates optional `resumeId` via OpenFeign. See [ADR-010](./decisions/ADR-010-resume-and-interview-bounded-contexts.md).

**Remaining:** Real object storage (S3), resume parsing pipeline.

---

### Interview Service — Resolved (Phase 6)

**Resolution:** Interview Service on `:8084` with rounds, status/outcome, retrospectives, and `/stats` endpoint. Frontend merges interview stats on dashboard. See [ADR-010](./decisions/ADR-010-resume-and-interview-bounded-contexts.md).

**Remaining:** Notification consumer for interview events; live dashboard composition fully from Interview Service only (optional UX improvement).

---

### Analytics Service

**Why deferred:** Dashboard aggregations are sufficient for Phase 2. No separate read model or warehouse exists.

**Benefits:**

- Historical trends, funnel analysis
- Offloads heavy queries from OLTP databases

**Suggested phase:** Post Phase 7 (only if scale demands it)

---

### Search Optimization

**Why deferred:** List endpoint supports status + company filter with DB indexes. Full-text search is not required at current scale.

**Benefits:**

- Faster company/title search
- Elasticsearch/OpenSearch integration

**Suggested phase:** Phase 6+ (when application volume grows)

---

### Distributed Tracing

**Why deferred:** Correlation IDs and structured logging cover single-hop and Kafka propagation. OpenTelemetry would add value for multi-service copilot tool chains and hybrid tunnel debugging.

**Benefits:**

- End-to-end request visibility across gateway, Feign, and copilot tool calls
- Latency debugging in production

**Suggested phase:** Phase 8 follow-up

---

### OpenFeign / Inter-Service HTTP — Resolved (Phase 6)

**Resolution:** OpenFeign clients for Application→Resume, Interview→Application, and Copilot→business services. See [ADR-011](./decisions/ADR-011-openfeign-synchronous-inter-service-calls.md).

---

### CI/CD Pipeline

**Status:** CI complete; deploy partial — GitHub Actions CI on PR ([`ci.yml`](../.github/workflows/ci.yml)); manual Vercel/Render deploy workflows ([`deploy-frontend.yml`](../.github/workflows/deploy-frontend.yml), [`deploy-backend.yml`](../.github/workflows/deploy-backend.yml)). Hybrid cloud deploy documented in [deployment.md](./deployment.md).

**Remaining:**

- Automated deploy on merge (optional)
- Monitoring/alerting for cloud services

**Suggested phase:** Phase 8 follow-up

---

### Legacy Documentation (`api-contracts.md`)

**Why deferred:** Original design spec written before Phase 2 implementation. Describes different field names (`roleTitle` vs `jobTitle`), separate referrals table, `POST /offers` vs `PUT /offer`, and unimplemented services.

**Benefits:**

- Single source of truth ([api-overview.md](./api-overview.md))
- Less confusion for reviewers

**Suggested phase:** Resolved — use [api-overview.md](./api-overview.md) as the API reference (`api-contracts.md` removed)

---

### Copilot In-Memory Guardrail Stores — Resolved

**Why it existed:** Initial copilot-service used `ConcurrentHashMap` for rate limiting, idempotency, and confirmation tokens. Maps grew unbounded for inactive users and were incorrect across multiple replicas.

**Resolution:** Redis-backed guardrail stores with bounded in-memory fallback. See [ADR-013](./decisions/ADR-013-redis-distributed-copilot-guardrails.md).

---

### LLM Token-Per-Minute (TPM) Quota Tracking

**Why deferred:** Application-level RPM/RPD quota ([ADR-014](./decisions/ADR-014-application-level-llm-quota-governance.md)) protects the shared Groq/Gemini org budget from call-count exhaustion. Provider TPM limits (8–12K tokens/min on Groq free tier) can still bind before RPM for long prompts.

**Benefits:**

- Prevent silent TPM 429s when call count is under budget
- More accurate capacity planning for conversation history growth

**Suggested phase:** Post Phase 7 — when copilot usage patterns justify token accounting from `ChatResponse` usage metadata

---

## Summary Table

| Item | Status | Priority |
|------|--------|----------|
| Shared security module | Resolved | — |
| Clerk `azp` validation | Deferred | Medium |
| `@PreAuthorize` | Deferred | Medium |
| Kafka / events (core) | Resolved | — |
| Notification email/inbox | Partial | Medium |
| Resume Service | Resolved | — |
| Interview Service + Feign | Resolved | — |
| CI (PR checks) | Resolved | — |
| Cloud deploy + manual CD | Resolved (portfolio) | — |
| Monitoring / auto-deploy | Deferred | Medium |
| Distributed tracing (OpenTelemetry) | Deferred | Low |
| Analytics / search | Deferred | Low |
| LLM TPM quota tracking | Deferred | Low |
| S3 resume storage | Deferred | Low |
