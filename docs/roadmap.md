# CareerFlow Roadmap

Realistic phased plan based on current implementation status. Items marked ✅ are complete.

---

## ✅ Phase 1 — Identity & User Service

**Status:** Complete

- Clerk application with Email + Google sign-in
- Docker Compose for PostgreSQL, Kafka, Redis
- API Gateway with user-service route
- User Service with JWT validation and lazy user sync
- Candidate profile GET/PUT
- Bruno collection for auth and user endpoints

---

## ✅ Phase 2 — Application Service

**Status:** Complete

- Application CRUD and listing with filters/pagination
- Status updates with activity logging
- Offer upsert (one per application)
- Activity timeline and dashboard aggregations
- Flyway migrations (V1–V3)
- Feature-based package structure
- JWT ownership enforcement (404 on cross-user access)
- Integration tests (8 passing)
- Bruno collection for application endpoints

---

## Phase 3 — Observability & Production Readiness

**Status:** Complete

Goal: Make the existing services operable and consistent before adding new domains.

| Item | Status |
|------|--------|
| Structured logging | ✅ JSON in `prod` profile; human-readable in `dev` |
| Correlation IDs | ✅ `X-Request-ID` via gateway and `shared-common` |
| Exception handling | ✅ RFC 7807 `ProblemDetail` with `requestId` (all services) |
| Metrics | ✅ Prometheus via `/actuator/prometheus` |
| Health checks | ✅ Liveness/readiness probes |
| Configuration | ✅ Spring profiles; externalized env vars |
| Flyway (user-service) | ✅ `V1`–`V2` migrations; `ddl-auto: validate` |
| Bruno fixes | ✅ Readiness/prometheus checks; inherited auth |
| User-service tests | ✅ Repository, service, and security tests |
| Documentation | ✅ Updated architecture, status, ADR-007 |

**Deferred from original Phase 3 plan:** Shared security module and `@PreAuthorize` (revisit when more business services exist).

**Not in Phase 3:** New business domains, Kafka, cloud deployment.

---

## ✅ Phase 4 — Frontend MVP

**Status:** Complete

- React SPA (dashboard, applications, profile) via Clerk (`@clerk/react`)
- All API calls through API Gateway (`:9000`) with Axios interceptors
- Dashboard with metrics, status chart, and activity feed
- Applications list (filters, pagination), create, detail, status update, offer management
- Candidate profile view and edit
- Gateway CORS for `http://localhost:5173`; Vite `/api` dev proxy
- TanStack Query, React Hook Form + Zod, shadcn/ui, Recharts, next-themes

---

## ✅ Phase 4.1 — Self-Service Registration & Onboarding

**Status:** Complete

- Clerk self-registration + Google sign-in; new users default to `CANDIDATE`
- Frontend landing screen with Sign In / Create Account (`AuthLanding`), replacing unconditional auto-redirect to login
- Profile completion banner on dashboard (dismissible nudge to `/profile`); no route gate
- No backend changes — lazy `User`/`CandidateProfile` sync unchanged (see [ADR-008](./decisions/ADR-008-self-service-registration-and-onboarding.md))

**Deferred:** SMTP + `verifyEmail: true` (required before public/non-local deployment); real Google OAuth credentials (realm export ships with placeholders).

---

## ✅ Phase 5 — Event-Driven Architecture

**Status:** Complete

Goal: Decouple side effects and enable notifications.

| Item | Status |
|------|--------|
| Kafka | ✅ KRaft broker in Docker Compose; Spring Kafka producers/consumers |
| Domain events | ✅ `ApplicationCreated`, `ApplicationStatusChanged`, `OfferAdded`, `OfferUpdated` |
| Transactional outbox | ✅ Application Service outbox table + poller |
| Notification Service | ✅ Consumes events; stub logging; idempotent `processed_events` |
| Event schema | ✅ Versioned JSON envelope ([ADR-009](./decisions/ADR-009-kafka-event-driven-architecture.md)) |
| Reliability | ✅ Consumer retries + DLT; outbox retry/failed state; Micrometer counters |

**Deferred:** Avro/Schema Registry, SMTP/email delivery, in-app notification inbox API.

---

## ✅ Phase 6 — Resume & Interview Management

**Status:** Complete

Goal: Implement resume and interview bounded contexts and enrich application tracking.

| Item | Status |
|------|--------|
| Resume Service | ✅ Gradle module on port 8082 |
| Flyway migrations | ✅ `careerflow_resume` — `resumes`, `outbox_events` |
| Resume CRUD APIs | ✅ Register, list, update, delete, set primary |
| File storage | ✅ Metadata + mock local storage URL |
| Interview Service | ✅ Gradle module on port 8084 |
| Interview CRUD + retros | ✅ Schedule, update, status/outcome, retrospective, stats |
| OpenFeign integration | ✅ Interview→Application validation; Application→Resume validation |
| Application ↔ Resume link | ✅ Optional `resumeId` on applications (Flyway V5) |
| Domain events | ✅ Outbox + Kafka for ResumeUploaded/Deleted, InterviewScheduled/Completed |
| Frontend | ✅ Resumes page, interview tab on application detail, dashboard merge |
| ADRs | ✅ ADR-010 (bounded contexts), ADR-011 (OpenFeign) |

**Deferred:** Real object storage (S3), resume parsing, notification consumption of resume/interview events.

---

## ✅ Phase 7 — AI Copilot

**Status:** Complete

Goal: Enterprise-style AI copilot with chat, server-side voice STT, and tool-calling (no direct DB access).

| Item | Status |
|------|--------|
| copilot-service (:8087) | ✅ Gradle module + `careerflow_copilot` DB |
| Tool-calling agent | ✅ Read auto-exec; write requires confirmation |
| LLM providers | ✅ Gemini (default) + Groq via OpenAI-compatible API |
| Voice STT | ✅ Groq Whisper (`whisper-large-v3-turbo`) via `POST /stt` (ADR-020) |
| Frontend | ✅ Copilot page, resizable/closable dock, SSE chat |
| Gateway route | ✅ `/api/v1/copilot/**` |
| ADR-012 | ✅ Tool-calling bounded context |
| Redis guardrails | ✅ Distributed rate limit, idempotency, confirmation tokens (ADR-013) |
| LLM org quota | ✅ Application-level RPM/RPD at provider boundary (ADR-014) |
| Dock session UX | ✅ Tab-scoped session pointer + idle TTL (ADR-015) |

**Deferred:** Server-side TTS, Kafka copilot action events, Langfuse tracing.

---

## ✅ Phase 8 — Deployment

**Status:** Complete (portfolio hybrid scope)

Goal: Repeatable builds, automated testing, cloud-ready deployment.

| Item | Status |
|------|--------|
| GitHub Actions CI | ✅ `ci.yml` — Gradle + frontend on PR |
| Copilot Redis CI | ✅ `copilot-redis-test.yml` (weekly / manual) |
| Deploy workflows | ✅ Manual Vercel + Render deploy hooks |
| `.env.example` templates | ✅ Root, infra, per-service, production frontend |
| Dockerfiles | ✅ Shared backend + frontend nginx |
| Render Blueprint | ✅ `render.yaml` (4 core services) |
| Vercel config | ✅ `vercel.json` |
| Hybrid tunneling docs | ✅ [deployment.md](./deployment.md), [ADR-021](./decisions/ADR-021-deployment-targets-vercel-render-neon-upstash.md) |
| Kubernetes local demo | ✅ `/k8s` + Kind scripts |
| Portfolio demo banner | ✅ Production-only frontend info banner |
| Copilot Render OOM fix | ✅ Tool-routing embedding disabled on free tier |
| Clerk IdP migration | ✅ [ADR-022](./decisions/ADR-022-clerk-as-identity-provider.md) |
| Monitoring / alerting | Planned |
| Auto-deploy on merge | Planned (optional) |

---

## Explicitly Out of Scope (for now)

These are mentioned in design docs but not committed to a phase:

- Mobile client
- Analytics warehouse
- Full-text search (Elasticsearch)
- Multi-tenant organization support
- Payment/billing

---

## How to Use This Roadmap

Phases 1–8 are **complete** for the portfolio scope. Use this document as:

1. **Historical record** — what was delivered in each phase and which ADRs apply.
2. **Follow-up tracker** — Phase 8 remaining items (monitoring, auto-deploy) and deferred items in each phase.
3. **Maintenance guide** — when adding features, update [project-status.md](./project-status.md), [api-overview.md](./api-overview.md), Bruno collections, and add ADRs for significant architecture changes.

See also: [technical-debt.md](./technical-debt.md), [project-status.md](./project-status.md), [docs hub](./README.md).
