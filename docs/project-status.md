# CareerFlow Project Status

Last updated: August 2026 (Phase 8 portfolio deployment complete)

---

## Project Vision

CareerFlow is an **Identity-Aware Job Application Tracker** built to demonstrate production-style backend engineering: OAuth2/OIDC authentication, microservice boundaries, database-per-service isolation, and secure multi-tenant data access.

The platform helps software engineers track job applications, referrals, offers, and career activity in one place—without storing identity data redundantly across services.

---

## High-Level Architecture

```mermaid
graph LR
    Client[React SPA / Bruno] -->|Bearer JWT| Gateway[API Gateway :9000]
    Gateway --> UserService[User Service :8081]
    Gateway --> AppService[Application Service :8083]
    Gateway --> ResumeService[Resume Service :8082]
    Gateway --> InterviewService[Interview Service :8084]
    Gateway --> CopilotService[Copilot Service :8087]

    Clerk[Clerk hosted] -->|Issues JWT| Client
    UserService --> UserDB[(careerflow_user)]
    AppService --> AppDB[(careerflow_application)]
    ResumeService --> ResumeDB[(careerflow_resume)]
    InterviewService --> InterviewDB[(careerflow_interview)]
    CopilotService --> CopilotDB[(careerflow_copilot)]
```

Clients authenticate with Clerk, call the API Gateway with a JWT, and each downstream service validates the token locally before handling the request.

---

## Implementation Status Summary

| Area | Status |
|------|--------|
| Infrastructure (Docker Compose, PostgreSQL, Kafka, Redis) | **Completed** |
| Clerk IdP migration | **Completed** — see [ADR-022](./decisions/ADR-022-clerk-as-identity-provider.md) |
| API Gateway (path routing) | **Completed** |
| User Service (profile + JWT sync) | **Completed** (with known gaps — see limitations) |
| Application Service (applications, offers, activities, dashboard) | **Completed** |
| Resume Service | **Completed** |
| Interview Service | **Completed** |
| Shared observability module | **Completed** |
| Frontend (React SPA) | **Completed** |
| Notification Service (event consumer stub) | **Completed** |
| **Copilot Service** | **Completed** |
| Event-driven architecture (Kafka) | **Completed** |
| Deployment (CI, Docker, hybrid cloud, k8s) | **Completed** — portfolio hybrid stack; see [deployment.md](./deployment.md); copilot embedding disabled on Render free tier (OOM) |

---

## Completed Phases

### Phase 1 — Identity & User Service ✅

- Clerk JWT validation via `issuer-uri` (`CLERK_ISSUER_URI`)
- Shared `ClerkRoleConverter` in `shared-common`
- JWT validation via Clerk JWKS (issuer discovery)
- Lazy user sync from JWT claims on first authenticated request
- Candidate profile CRUD scoped to authenticated user
- API Gateway route for `/api/v1/users/**`

### Phase 2 — Application Service ✅

- Gradle module with Flyway migrations (`V1`–`V3`)
- Feature-based package structure (`application`, `offer`, `activity`, `shared`)
- Full application lifecycle APIs (create, list, detail, status update)
- Offer upsert (`PUT /offer`)
- Activity timeline and automatic audit logging
- Dashboard with DB aggregation queries
- Ownership enforcement via JWT `sub` (404 on cross-user access)
- Integration tests (repository, service, security)
- Bruno API collection for application-service endpoints

### Phase 3 — Observability & Production Readiness ✅

- `shared-common` module: correlation IDs, access logging, shared exception handling
- `X-Request-ID` propagation through gateway and business services
- Profile-aware logging (plain text in `dev`, JSON in `prod`)
- RFC 7807 `ProblemDetail` errors with `requestId` across all services
- Liveness/readiness probes and Prometheus metrics
- Externalized configuration via Spring profiles and environment variables
- User Service Flyway migrations (`V1`–`V2`); `ddl-auto: validate`
- User Service tests (7 passing)
- Bruno collection updates (readiness, prometheus, inherited auth)
- ADR-007: Correlation ID propagation

**Deferred:** Shared security module extraction and `@PreAuthorize` (intentionally postponed).

### Phase 4 — Frontend MVP ✅

- React + TypeScript + Vite SPA in `frontend/`
- Clerk hosted sign-in via `@clerk/react`
- All API calls through API Gateway (`:9000`) with Axios interceptors
- Dashboard with metrics, status chart, and activity feed
- Applications list (filters, pagination), create, detail, status update, offer management
- Candidate profile view and edit
- Gateway CORS for `http://localhost:5173`; Vite `/api` dev proxy
- TanStack Query, React Hook Form + Zod, shadcn/ui, Recharts, next-themes

### Phase 4.1 — Self-Service Registration & Onboarding ✅

- Clerk self-registration and Google sign-in (Dashboard config)
- New users default to `CANDIDATE`; set `public_metadata.role = "ADMIN"` for admins
- Frontend landing screen (`AuthLanding`) with **Sign In** / **Create Account** (Clerk modals)
- Frontend profile completion banner on the dashboard (`ProfileCompletionBanner`): dismissible nudge when profile lacks target role or skill; links to `/profile` without blocking other routes
- No backend or database changes — lazy `User`/`CandidateProfile` sync (`UserService.getOrSyncUser`) is unchanged; see [ADR-008](./decisions/ADR-008-self-service-registration-and-onboarding.md)

### Phase 5 — Event-Driven Architecture ✅

- Apache Kafka (KRaft) + Kafka UI in Docker Compose
- `shared-events` module: versioned JSON envelope + payload contracts
- Application Service transactional outbox (`V4` migration) + scheduled poller
- Domain events: `ApplicationCreated`, `ApplicationStatusChanged`, `OfferAdded`, `OfferUpdated`
- Notification Service (`:8085`) consumes events with idempotent `processed_events` table
- Consumer retries + DLT topic; correlation ID propagation via Kafka headers
- ADR-009: Kafka + outbox + JSON envelope

**Deferred:** Avro/Schema Registry, SMTP/email, in-app notification inbox API.

### Phase 6 — Resume & Interview Management ✅

- Resume Service (`:8082`): CRUD for resume versions, mock storage URLs, parse status metadata, transactional outbox
- Interview Service (`:8084`): interview rounds, status/outcome, retrospectives, dashboard stats endpoint
- OpenFeign sync validation: Interview→Application, Application→Resume (ADR-011)
- Optional `resume_id` on applications (Flyway V5)
- Domain events: `ResumeUploaded`, `ResumeDeleted`, `InterviewScheduled`, `InterviewCompleted`
- Frontend: Resumes page, Interviews tab on application detail, dashboard merges interview stats
- ADR-010, ADR-011

### Phase 7 — AI Copilot ✅

- Copilot Service (`:8087`): SSE chat, conversation persistence, tool-calling agent
- LLM providers: Gemini (default) and Groq (OpenAI-compatible), switchable via `COPILOT_LLM_PROVIDER`
- Tool executor calls existing services via OpenFeign with user JWT (no direct DB access)
- Write tools require human confirmation; idempotency keys on mutations
- Clarification gate for incomplete write-tool args with multi-turn pending state; relaxed LLM-facing required fields for partial tool calls
- Tool-call history replay for valid Groq/OpenAI synthesis after read tools
- Re-plan synthesis reuse and blank-stream recovery (ADR-019): skips redundant fourth LLM call; non-streaming retry before contextual fallback
- Distributed guardrail state in Redis (rate limits, idempotency, confirmation tokens) with in-memory fallback
- Application-level LLM quota (RPM + RPD) enforced at provider boundary with cluster-wide cooldown on upstream 429
- Frontend: Copilot page, resizable/closable dock, Groq Whisper voice input (MediaRecorder → `/stt` → composer → chat)
- ADR-012, ADR-013, ADR-014, ADR-015, ADR-019, ADR-020

### Phase 8 — Deployment ✅

- GitHub Actions CI on PR (`ci.yml`) — Gradle backend + frontend build/test
- Manual deploy workflows for Vercel (`deploy-frontend.yml`) and Render (`deploy-backend.yml`)
- Copilot Redis integration test workflow (`copilot-redis-test.yml`)
- Shared backend Dockerfile + frontend nginx image
- Render Blueprint (`render.yaml`) — api-gateway, user, application, copilot on free tier
- Vercel SPA config (`vercel.json`); production env template (`frontend/.env.production.example`)
- Hybrid cloud deploy: Vercel + Render + Neon + Upstash; resume/interview via HTTP tunnels ([ADR-021](./decisions/ADR-021-deployment-targets-vercel-render-neon-upstash.md))
- Kubernetes local full-stack demo (`/k8s`)
- Frontend portfolio demo banner (production only) with link to GitHub repo
- Copilot tool-routing embedding disabled in prod / Render (512MB OOM prevention)

**Remaining (follow-up):** monitoring/alerting for cloud services; optional auto-deploy on merge to main.

---

## Service Responsibilities

| Service | Port | Database | Owns |
|---------|------|----------|------|
| **API Gateway** | 9000 | None | Routing only; forwards JWT unchanged |
| **User Service** | 8081 | `careerflow_user` | Users, candidate profiles |
| **Application Service** | 8083 | `careerflow_application` | Applications, offers, activities, outbox events |
| **Notification Service** | 8085 | `careerflow_notification` | Event consumption, idempotency, stub notifications |
| **Resume Service** | 8082 | `careerflow_resume` | Resume versions, storage metadata, parse status |
| **Copilot Service** | 8087 | `careerflow_copilot` + Redis | Conversations, messages, AI orchestration, tool registry, guardrail state |
| **Interview Service** | 8084 | `careerflow_interview` | Interview rounds, retrospectives |

**Ownership rule:** Application Service stores only `userId` (JWT subject). It does not store email, username, or name.

---

## Current API Summary

All public APIs use the prefix `/api/v1`. Gateway entry point: `http://localhost:9000`.

### User Service — Implemented

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/v1/users/me` | Current user (synced from JWT) |
| GET | `/api/v1/users/me/profile` | Candidate profile |
| PUT | `/api/v1/users/me/profile` | Update candidate profile |

### Application Service — Implemented

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/v1/applications` | Create application |
| GET | `/api/v1/applications` | List applications (paginated, filterable) |
| GET | `/api/v1/applications/{id}` | Application detail + offer + recent activities |
| PATCH | `/api/v1/applications/{id}/status` | Update status + activity log |
| PUT | `/api/v1/applications/{id}/offer` | Create or replace offer |
| GET | `/api/v1/applications/activities` | User activity timeline |
| GET | `/api/v1/applications/dashboard` | Aggregated metrics |

See [api-overview.md](./api-overview.md) for request/response schemas.

### Resume Service — Implemented

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/v1/resumes` | Create resume version |
| GET | `/api/v1/resumes` | List user's resumes |
| GET | `/api/v1/resumes/{id}` | Get resume |
| PUT | `/api/v1/resumes/{id}` | Update metadata |
| PUT | `/api/v1/resumes/{id}/primary` | Set as primary |
| DELETE | `/api/v1/resumes/{id}` | Delete resume |

### Interview Service — Implemented

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/v1/interviews` | Schedule interview round |
| GET | `/api/v1/interviews` | List/filter interviews |
| GET | `/api/v1/interviews/stats` | Dashboard aggregation |
| GET | `/api/v1/interviews/{id}` | Get interview |
| PUT | `/api/v1/interviews/{id}` | Update details |
| PATCH | `/api/v1/interviews/{id}/status` | Update status |
| PATCH | `/api/v1/interviews/{id}/outcome` | Update outcome |
| PUT | `/api/v1/interviews/{id}/retrospective` | Upsert retrospective |
| GET | `/api/v1/interviews/{id}/retrospective` | Get retrospective |
| DELETE | `/api/v1/interviews/{id}` | Delete interview |

Application create accepts optional `resumeId` (validated via Feign).

### Copilot Service — Implemented

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/v1/copilot/conversations` | Create conversation |
| GET | `/api/v1/copilot/conversations` | List conversations (paginated) |
| GET | `/api/v1/copilot/conversations/{id}` | Conversation detail + messages |
| POST | `/api/v1/copilot/chat` | SSE chat stream (`text/event-stream`) |

Chat SSE events: `token`, `tool_call`, `confirmation_required`, `tool_result`, `message`, `error`, `done`.

Write tools require client confirmation via `confirmationToken` in a follow-up chat request.

Multi-turn write actions use backend-owned **ActionSession** state (ADR-017): declarative slot specs, deterministic slot ladder, session-pinned routing, prose-clarification interception, and capability-denial retry. Temporal args use split local date/time slots with a single UTC conversion at tool execution (ADR-018). Redis key: `copilot:action-session:v3:{userId}:{conversationId}`.

Copilot agent packages: `agent.session`, `agent.slots`, `agent.temporal` (`TemporalSlotCodec`, decomposer/composer, sanity guard).

Environment: `GEMINI_API_KEY` (default provider) or `GROQ_API_KEY` with `COPILOT_LLM_PROVIDER=groq`.

---

## Infrastructure Components

| Component | Location | Notes |
|-----------|----------|-------|
| Docker Compose | `infrastructure/docker-compose.yml` | PostgreSQL 16 + Kafka KRaft + Kafka UI + Redis |
| DB init script | `infrastructure/postgres/init.sql` | Creates 6 logical databases |
| Gradle monorepo | `backend/` | Spring Boot 3.3, Java 21 |
| Bruno collection | `bruno/` | OpenCollection YAML requests |

**Databases created at startup:**

- `careerflow_user`
- `careerflow_resume`
- `careerflow_application`
- `careerflow_interview`
- `careerflow_notification`
- `careerflow_copilot`

---

## Security Architecture

1. **Authentication:** Clerk issues JWT session tokens (OAuth2/OIDC).
2. **Gateway:** Stateless path-based routing; does **not** validate JWTs.
3. **Services:** Each service is an OAuth2 resource server validating JWTs via Clerk issuer/JWKS (`CLERK_ISSUER_URI`).
4. **Authorization:** All endpoints require authentication except actuator health/info.
5. **Ownership:** Business logic scopes queries to `jwt.getSubject()`. Cross-user resource access returns **404 Not Found** (application-service).
6. **Roles:** Clerk `metadata.role` (from `public_metadata`) mapped to Spring authorities via shared `ClerkRoleConverter`. Method-level `@PreAuthorize` is enabled but **not yet applied** to controllers.

**Self-registration:** via Clerk Dashboard. New users default to `CANDIDATE`. Set `public_metadata.role = "ADMIN"` in Clerk for admin users. See [setup-guide.md](./setup-guide.md) and [ADR-022](./decisions/ADR-022-clerk-as-identity-provider.md).

**Data migration:** Clerk user IDs differ from legacy Keycloak UUIDs — wipe local DB volumes and re-register after migration.

---

## Database Ownership

| Database | Schema management | Tables (current) |
|----------|-------------------|-------------------|
| `careerflow_user` | Flyway + Hibernate `validate` | `users`, `candidate_profiles`, `candidate_skills` |
| `careerflow_application` | Flyway + Hibernate `validate` | `applications`, `offers`, `activities` |
| `careerflow_resume` | Flyway + Hibernate `validate` | `resumes`, `outbox_events` |
| `careerflow_interview` | Flyway + Hibernate `validate` | `interviews`, `interview_retrospectives`, `outbox_events` |

Application Service Flyway migrations:

- `V1__create_applications.sql`
- `V2__create_offers.sql`
- `V3__create_activities.sql`
- `V4__create_outbox_events.sql`
- `V5__add_resume_id_to_applications.sql`

User Service Flyway migrations:

- `V1__create_users.sql`
- `V2__create_candidate_profiles.sql`

Referral data is embedded in the `applications` table (not a separate `referrals` table).

---

## Testing Status

| Module | Tests | Status |
|--------|-------|--------|
| application-service | 8 tests | **Passing** |
| resume-service | 2 tests (security) | **Passing** |
| interview-service | 2 tests (security) | **Passing** |
| copilot-service | 90+ tests | **Passing** |
| user-service | 7 tests (repository, service, security) | **Passing** (H2 in-memory, `test` profile) |
| api-gateway | None | **Not implemented** |

Critical security tests: cross-user application access returns 404; unauthenticated user-service requests return 401.

Run tests:

```bash
cd backend && ./gradlew :application-service:test :user-service:test :resume-service:test :interview-service:test :copilot-service:test
```

---

## Technical Highlights

- **Java 21** and **Spring Boot 3.3** multi-module Gradle project
- **Database-per-service** with logical isolation on a shared PostgreSQL instance
- **Local JWT validation** (JWKS via issuer-uri) — no per-request introspection calls to Clerk
- **Flyway** versioned migrations in application-service and user-service
- **Optimistic locking** (`@Version`) on applications
- **Unidirectional JPA relationships** — offers and activities reference `applicationId` only
- **Dashboard aggregations** via repository count/GROUP BY queries (not in-memory)
- **Correlation IDs** (`X-Request-ID`) and structured logging via `shared-common`
- **Global exception handler** with RFC 7807 `ProblemDetail` responses (`shared-common`)
- **Prometheus metrics** and liveness/readiness probes
- **Transactional outbox** + Kafka domain events (`shared-events`, ADR-009)
- **Notification Service** stub consumer with idempotent `processed_events`

---

## Current Limitations

1. **No `@PreAuthorize` role checks** on controllers despite Clerk roles being mapped (deferred).
3. **Gateway does not validate JWTs** — invalid tokens fail at downstream services.
4. **CI/CD pipeline** — CI on PR complete; deploy is manual via GitHub Actions workflows ([deployment.md](./deployment.md)). Monitoring/alerting not configured.
5. **No real email/SMS notifications** — stub logging only; SMTP deferred.
6. **No distributed tracing** (OpenTelemetry) — correlation IDs provide log-level tracing only.

---

## Known Technical Debt

See [technical-debt.md](./technical-debt.md) and [decisions/](./decisions/) for detailed tracking.

High-priority follow-ups:

- `@PreAuthorize` role enforcement
- Avro/Schema Registry for event contracts
- Real email delivery (SMTP)
- Cloud monitoring/alerting

---

## Roadmap follow-ups

Phases 1–8 are **complete** for portfolio scope. See [roadmap.md](./roadmap.md) for phase history and remaining items (monitoring, auto-deploy, SMTP, S3 storage).
