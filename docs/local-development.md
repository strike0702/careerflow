# CareerFlow Local Development Guide

> **See also:** [Documentation hub](./README.md) · [Setup guide](./setup-guide.md) · [Deployment](./deployment.md)

This document outlines configurations, properties, and run instructions for building, running, and testing CareerFlow microservices locally.

---

## 1. Directory Structure

```
CareerFlow/
├── backend/
│   ├── shared-common/          # Correlation IDs, logging, shared exception handling
│   ├── shared-events/          # Versioned JSON domain event contracts
│   ├── api-gateway/            # Port 9000
│   ├── user-service/           # Port 8081
│   ├── application-service/    # Port 8083
│   ├── resume-service/         # Port 8082
│   ├── interview-service/      # Port 8084
│   ├── notification-service/   # Port 8085
│   └── copilot-service/        # Port 8087
├── infrastructure/             # Docker Compose (PostgreSQL + Kafka + Redis)
├── frontend/                   # React SPA (Vite, port 5173)
├── bruno/                      # API test collection
└── docs/
```

---

## 2. Spring Profiles

| Profile | Purpose | Activated by |
|---------|---------|--------------|
| `dev` | Local development (default) | `SPRING_PROFILES_ACTIVE=dev` or default in `application.yml` |
| `prod` | Production-style JSON logging | `SPRING_PROFILES_ACTIVE=prod` |
| `test` | Integration tests (H2 in-memory) | `@ActiveProfiles("test")` in test classes |

Development-only settings (`show-sql`, Hibernate SQL debug logging) are confined to `application-dev.yml`.

---

## 3. Environment Variables

All services support externalized configuration via environment variables. Templates: root [`.env.example`](../.env.example) and per-service `backend/*/`.env.example`. Hybrid cloud deploy: [deployment.md](./deployment.md#hybrid-tunneling).

| Variable | Used by | Default |
|----------|---------|---------|
| `SPRING_PROFILES_ACTIVE` | All | `dev` |
| `SERVER_PORT` | All | 9000, 8081–8085, 8087 |
| `DATABASE_URL` | All DB-backed services | `jdbc:postgresql://localhost:5432/careerflow_*` |
| `DATABASE_USERNAME` | All DB-backed services | `postgres` |
| `DATABASE_PASSWORD` | All DB-backed services | `password` |
| `CLERK_ISSUER_URI` | All except api-gateway | Clerk Frontend API URL (issuer) |
| `CLERK_SECRET_KEY` | user-service | Clerk secret key (webhook metadata updates) |
| `CLERK_WEBHOOK_SIGNING_SECRET` | user-service | Clerk webhook signing secret (`whsec_…`) |
| `CORS_ALLOWED_ORIGINS` | api-gateway | `http://localhost:5173` |
| `USER_SERVICE_URI` | api-gateway | `http://localhost:8081` |
| `RESUME_SERVICE_URI` | api-gateway | `http://localhost:8082` |
| `APPLICATION_SERVICE_URI` | api-gateway | `http://localhost:8083` |
| `INTERVIEW_SERVICE_URI` | api-gateway | `http://localhost:8084` |
| `COPILOT_SERVICE_URI` | api-gateway | `http://localhost:8087` |
| `RESUME_SERVICE_URL` | application-service, copilot-service | `http://localhost:8082` |
| `APPLICATION_SERVICE_URL` | interview-service, copilot-service | `http://localhost:8083` |
| `INTERVIEW_SERVICE_URL` | copilot-service | `http://localhost:8084` |
| `USER_SERVICE_URL` | copilot-service | `http://localhost:8081` |
| `KAFKA_BOOTSTRAP_SERVERS` | resume, application, interview, notification | `localhost:9092` |
| `CAREERFLOW_EVENTS_KAFKA_ENABLED` | application-service | `true` |
| `REDIS_URL` | copilot-service | `redis://localhost:6379` |
| `REDIS_HOST` / `REDIS_PORT` | copilot-service (fallback in URL default) | `localhost` / `6379` |
| `COPILOT_GUARDRAIL_STORE` | copilot-service | `redis` |
| `COPILOT_LLM_PROVIDER` | copilot-service | `groq` |
| `GEMINI_API_KEY` / `GROQ_API_KEY` | copilot-service | (empty) |
| `GROQ_STT_MODEL` | copilot-service | `whisper-large-v3-turbo` |
| `COPILOT_STT_ENABLED` | copilot-service | `true` |
| `COPILOT_STT_LANGUAGE` | copilot-service | `en` |

Example — run user-service against a custom database:

```bash
DATABASE_URL=jdbc:postgresql://localhost:5432/careerflow_user \
DATABASE_PASSWORD=secret \
./gradlew :user-service:bootRun
```

---

## 4. Correlation IDs

Send an optional `X-Request-ID` header on any request. If omitted:

- The **gateway** generates a UUID and propagates it downstream.
- **Business services** generate one for direct calls (bypassing the gateway).

The same ID appears in response headers, access logs, and error payloads (`requestId` field).

---

## 5. Actuator Endpoints

Unauthenticated (permitted in security config for business services):

| Endpoint | Purpose |
|----------|---------|
| `GET /actuator/health/liveness` | Process is alive |
| `GET /actuator/health/readiness` | Ready to serve (includes DB check on services with datasource) |
| `GET /actuator/prometheus` | Prometheus scrape metrics |
| `GET /actuator/info` | Application info |

Bruno requests are available under **Actuator** in the collection.

---

## 6. Build & Run Workflow

```bash
# 1. Start infrastructure
cd infrastructure && docker compose up -d

# 2. Build all modules
cd backend && ./gradlew clean build

# 3. Run services (separate terminals)
./gradlew :api-gateway:bootRun
./gradlew :user-service:bootRun
./gradlew :application-service:bootRun
./gradlew :resume-service:bootRun
./gradlew :interview-service:bootRun
./gradlew :notification-service:bootRun
```

Run tests:

```bash
./gradlew :application-service:test :user-service:test :resume-service:test :interview-service:test :notification-service:test :copilot-service:test
```

Copilot Redis integration tests (requires Docker):

```bash
./gradlew :copilot-service:redisTest
```

---

## 8. Kafka (Phase 5)

Kafka starts with infrastructure:

```bash
cd infrastructure && docker compose up -d
```

| Component | URL |
|-----------|-----|
| Kafka broker | `localhost:9092` |
| Kafka UI | `http://localhost:8086` |
| Redis | `localhost:6379` (copilot guardrail state) |

**Existing Postgres volume:** if `careerflow_notification` DB missing, create manually:

```bash
docker exec -it careerflow-postgres psql -U postgres -c "CREATE DATABASE careerflow_notification;"
docker exec -it careerflow-postgres psql -U postgres -c "CREATE DATABASE careerflow_copilot;"
```

**Verify event flow:** create application via API, check notification-service logs for `action=would_notify`. Kafka UI shows messages on `careerflow.application.events`.

---

## 7. User Service Flyway Baseline

If your local `careerflow_user` database already has tables created by Hibernate before Phase 3, Flyway uses `baseline-on-migrate: true` to adopt the existing schema without re-running `V1`/`V2` on populated databases. Fresh environments apply migrations normally.

---

## 9. Frontend Development

The React SPA lives in `frontend/` and communicates **only** with the API Gateway.

| Item | Value |
|------|-------|
| Dev server | `http://localhost:5173` |
| Vite proxy | `/api` → `http://localhost:9000` |
| Auth | Clerk (`@clerk/react`) — sign in via hosted modal |

Unauthenticated visitors land on a CareerFlow welcome screen (`AuthLanding`) with **Sign In** and **Create Account** buttons — both open Clerk modals via `AuthProvider`; the SPA has no custom auth form. New accounts default to `CANDIDATE` role unless `public_metadata.role` is set in Clerk Dashboard.

After first login, if the candidate profile has no target role or no skill yet, the dashboard shows a dismissible **Complete your profile** banner with a link to `/profile`. The rest of the app stays accessible. See [architecture.md](./architecture.md#frontend-profile-completion-nudge) and [ADR-022](./decisions/ADR-022-clerk-as-identity-provider.md).

```bash
cd frontend
cp .env.example .env.development
npm install
npm run dev
```

Environment variables (`frontend/.env.development`):

| Variable | Default | Purpose |
|----------|---------|---------|
| `VITE_CLERK_PUBLISHABLE_KEY` | *(required)* | Clerk publishable key from Dashboard |
| `VITE_API_BASE_URL` | *(empty)* | Empty uses Vite `/api` proxy; set to gateway URL for direct calls |

**CORS:** The API Gateway allows `http://localhost:5173`. Add `http://localhost:5173` to Clerk allowed origins.

**Full stack startup order:**

1. `cd infrastructure && docker compose up -d` (includes Redis for copilot-service)
2. Start backend services (gateway, user-service, application-service, resume-service, interview-service, notification-service, copilot-service)
3. Provide the copilot API keys: `cd backend/copilot-service && cp .env.example .env`, then fill in `GEMINI_API_KEY` for chat (or set `COPILOT_LLM_PROVIDER=groq` and `GROQ_API_KEY`). **Voice input always requires `GROQ_API_KEY`** even when chat uses Gemini. The `.env` file is git-ignored and loaded automatically on `bootRun`. Exported OS environment variables still take precedence.

**Copilot Redis:** guardrail state (rate limits, idempotency, confirmation tokens) defaults to Redis. Ensure `careerflow-redis` is running (`docker compose up -d redis`). Set `COPILOT_GUARDRAIL_STORE=memory` only for isolated testing without Redis.

Copilot limits (free-tier friendly defaults in `application.yml`). All limits below apply **per chat turn** (one `POST /chat` request, or one confirm request) unless noted.

| Setting | Default | Scope | Purpose |
|---------|---------|-------|---------|
| `careerflow.copilot.rate-limit.requests-per-minute` | `8` | Per user | Fairness cap on chat HTTP requests |
| `careerflow.copilot.groq.quota.requests-per-minute` | `30` | Application (org) | Shared Groq upstream RPM budget (matches Groq free tier) |
| `careerflow.copilot.groq.quota.requests-per-day` | `1000` | Application (org) | Shared Groq daily budget (matches Groq free tier) |
| `careerflow.copilot.groq.quota.max-wait` | `2s` | Per LLM call | Bounded wait for a quota slot before rejecting |
| `careerflow.copilot.agent.max-tools-per-request` | `3` | Per chat turn | At most three downstream tool calls |
| `resilience4j.retry.instances.llmProvider.maxAttempts` | `1` | Per LLM call | No automatic LLM retries |

Each chat turn uses at most **three upstream LLM calls** on write flows (plan → optional re-plan → synthesize). Read-only turns use at most two. The application-level quota counts **each LLM call**, not each user message — so one user message can consume 2–3 org quota slots.

**Note:** `careerflow.copilot.agent.max-tool-iterations` exists in config but is unused; the orchestrator hardcodes up to two planning rounds.
4. `cd frontend && npm run dev`
5. Open `http://localhost:5173` and sign in via Clerk

---

## 10. Troubleshooting

### Token / JWKS errors

Ensure `CLERK_ISSUER_URI` matches your Clerk Frontend API URL (from Dashboard → API Keys). Local dev requires internet access to Clerk.

### Copilot errors

| Message / symptom | Likely cause | Fix |
|---|---|---|
| Rate limit reached | Copilot (8/min) or Groq/Gemini quota | Wait and retry; reduce chat frequency |
| Synthesis throttled after tool run | Org LLM quota/circuit open on final summary step | Turn still completes with a short fallback message; data changes are kept |
| "High traffic" fallback after read tools | Re-plan answer discarded and synthesis stream returned zero content (common with Groq gpt-oss) | Fixed in ADR-019: re-plan content reused; blank stream retried non-streaming before fallback — restart `copilot-service` |
| Copilot write tools fail with 503 | Redis not running | `docker compose up -d redis` in `infrastructure/` |
| LLM API key missing or invalid | Wrong or missing key for active provider | Set `COPILOT_LLM_PROVIDER=groq` + `GROQ_API_KEY` (or Gemini equivalents) in `backend/copilot-service/.env`, restart service |
| Tool call failed | Model returned invalid tool args | Rephrase request; for status changes mention company name |
| Confirm dialog shown but status unchanged | Write not confirmed | Click **Confirm** in the copilot dialog |
| Raw `<function=...>` text in chat | Fixed in latest copilot-service — restart backend | Pull latest and restart `copilot-service` |

Provider switch requires restart:

```env
COPILOT_LLM_PROVIDER=groq
GROQ_API_KEY=your-key
```

### Schema validation failures

If Hibernate `ddl-auto: validate` fails after pulling schema changes, run Flyway migrations against a clean database or align your local schema with the service's `db/migration/` folder.

---

## Related docs

- [Documentation hub](./README.md)
- [setup-guide.md](./setup-guide.md)
- [deployment.md](./deployment.md)
- [api-overview.md](./api-overview.md)
