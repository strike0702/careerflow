# CareerFlow Deployment Guide

> **See also:** [Documentation hub](./README.md) · [Architecture — hybrid deploy](./architecture.md#13-hybrid-deployment) · [Local setup](./setup-guide.md)

This guide covers the **hybrid cloud portfolio stack**:

| Component | Platform |
|-----------|----------|
| Frontend SPA | Vercel (free) |
| Core backend (4 services) | Render (free) |
| PostgreSQL | Neon (serverless) |
| Copilot guardrails | Upstash Redis (serverless) |
| Clerk (hosted IdP) | Clerk Dashboard |
| resume, interview, notification, Kafka | **Local machine** + public tunnels |
| Full local demo | `/k8s` (Kind / Minikube) |
| CI/CD | GitHub Actions |

Environment templates live in `.env.example` files throughout the repo. See the root [`.env.example`](../.env.example) index.

---

## Architecture overview

```mermaid
graph TB
  subgraph cloud [Cloud]
    Vercel[Vercel SPA]
    RenderGW[api-gateway]
    RenderUS[user-service]
    RenderAS[application-service]
    RenderCP[copilot-service]
    Neon[(Neon Postgres)]
    Upstash[(Upstash Redis)]
  end

  subgraph local [Local machine]
    RS[resume-service]
    IS[interview-service]
    NS[notification-service]
    KF[Kafka]
  end

  subgraph tunnels [Public tunnels]
    TRS[resume tunnel]
    TIS[interview tunnel]
    TKF[kafka tcp tunnel]
  end

  Vercel --> RenderGW
  Vercel --> Clerk[Clerk hosted IdP]
  RenderGW --> RenderUS & RenderAS & RenderCP
  RenderGW --> TRS & TIS
  RenderAS --> TRS
  RenderAS --> TKF
  RenderCP --> TRS & TIS
  RenderUS & RenderAS & RenderCP --> Clerk
  RenderUS & RenderAS & RenderCP --> Neon
  RenderCP --> Upstash
```

---

## Hybrid tunneling

Four **HTTP** deferred services run locally during cloud demos. Render and Vercel reach them through **ngrok** or **Cloudflare Tunnel** public URLs. **Clerk** is hosted — no IdP tunnel.

**Kafka is disabled on Render by default** (`CAREERFLOW_EVENTS_KAFKA_ENABLED=false` in [`render.yaml`](../render.yaml)). TCP tunnels (ngrok paid tier) are required for cloud → local Kafka; without that, CRUD APIs work and outbox rows queue in Neon. Local dev and notification-service still use Kafka on `localhost:9092`.

### Why hybrid?

Render free tier fits ~4 web services, not 8 microservices + Kafka. Tunneling deferred services avoids paid tiers while keeping the full domain model demoable.

### Local startup checklist

1. **Infrastructure**
   ```bash
   cd infrastructure && docker compose up -d
   ```
   Starts Postgres (local DBs for deferred services), Kafka, Redis.

2. **Deferred Spring Boot services** (separate terminals)
   ```bash
   cd backend
   ./gradlew :resume-service:bootRun
   ./gradlew :interview-service:bootRun
   ./gradlew :notification-service:bootRun
   ```

3. **HTTP tunnels** (examples — replace with your tool of choice)

   | Local port | Service | Consumed by |
   |------------|---------|-------------|
   | 8082 | resume-service | `RESUME_SERVICE_URI`, `RESUME_SERVICE_URL` |
   | 8084 | interview-service | `INTERVIEW_SERVICE_URI`, `INTERVIEW_SERVICE_URL` |

   ```bash
   # ngrok (HTTP)
   ngrok http 8082   # resume
   ngrok http 8084   # interview
   ```

4. **Kafka (optional — off by default on Render)**

   The blueprint sets `CAREERFLOW_EVENTS_KAFKA_ENABLED=false` on `application-service`. No TCP tunnel or `KAFKA_BOOTSTRAP_SERVERS` needed for the default cloud deploy.

   To enable event publishing from Render (requires ngrok **paid** TCP or similar):

   ```bash
   ngrok tcp 9092
   ```

   Set on Render `application-service`:
   - `CAREERFLOW_EVENTS_KAFKA_ENABLED=true`
   - `KAFKA_BOOTSTRAP_SERVERS=<ngrok-tcp-host>:<port>`

   Local `notification-service` keeps `KAFKA_BOOTSTRAP_SERVERS=localhost:9092`.

5. **When Kafka is disabled** (default cloud) — outbox events accumulate in Neon; local notification-service does not receive cloud-originated events until Kafka is enabled and reachable.

### Render env vars (tunnel-dependent)

Set in Render dashboard after tunnels are running (`sync: false` in [`render.yaml`](../render.yaml)):

| Render service | Tunnel vars |
|----------------|-------------|
| api-gateway | `RESUME_SERVICE_URI`, `INTERVIEW_SERVICE_URI`, `CORS_ALLOWED_ORIGINS` |
| user-service | `CLERK_ISSUER_URI`, `CLERK_SECRET_KEY`, `CLERK_WEBHOOK_SIGNING_SECRET` |
| application-service | `CLERK_ISSUER_URI`, `RESUME_SERVICE_URL` |
| copilot-service | `CLERK_ISSUER_URI`, `RESUME_SERVICE_URL`, `INTERVIEW_SERVICE_URL` |

Example values (placeholders — do not commit live URLs):

```bash
CLERK_ISSUER_URI=https://your-instance.clerk.accounts.dev
RESUME_SERVICE_URI=https://def456.ngrok-free.app
RESUME_SERVICE_URL=https://def456.ngrok-free.app
```

### Vercel env vars

Set in Vercel project settings (see [`frontend/.env.production.example`](../frontend/.env.production.example)):

| Variable | Value |
|----------|-------|
| `VITE_CLERK_PUBLISHABLE_KEY` | Clerk publishable key from Dashboard |
| `VITE_API_BASE_URL` | Render api-gateway public URL |

### Clerk configuration

In the Clerk Dashboard:

1. Create an application and note the **Publishable key** and **Frontend API URL** (issuer).
2. Enable Email and Google sign-in.
3. Add custom session claim: `{"metadata": "{{user.public_metadata}}"}`
4. Add allowed origins: `http://localhost:5173`, your Vercel production URL, and preview URLs.
5. Set `CLERK_ISSUER_URI` on Render services to the Frontend API URL.
6. Configure Clerk webhook → `POST https://<api-gateway>/api/v1/users/webhooks/clerk` for event `user.created`. Set `CLERK_SECRET_KEY` and `CLERK_WEBHOOK_SIGNING_SECRET` on `careerflow-user-service`.
7. For admin users, set `public_metadata` to `{"role": "ADMIN"}` before first sign-in (webhook assigns `CANDIDATE` on `user.created`).

See [ADR-022](./decisions/ADR-022-clerk-as-identity-provider.md).

### Operational caveats

- Free ngrok URLs **change on restart** — update Render/Vercel env and redeploy/rebuild.
- Laptop and tunnels must stay **running** during cloud demos.
- Portfolio/demo scope only — not production HA (see [ADR-021](./decisions/ADR-021-deployment-targets-vercel-render-neon-upstash.md)).

---

## Neon PostgreSQL

One Neon project; seven logical databases (matches [`infrastructure/postgres/init.sql`](../infrastructure/postgres/init.sql)):

- `careerflow_user`, `careerflow_application`, `careerflow_copilot` → Render services
- Deferred services can use local Postgres from docker compose

Convert Neon connection string to JDBC for Spring Boot:

```bash
# Neon gives:
postgresql://user:pass@ep-xxx.neon.tech/careerflow_user?sslmode=require

# Spring expects:
jdbc:postgresql://ep-xxx.neon.tech/careerflow_user?sslmode=require
```

---

## Upstash Redis (copilot)

Set on Render `copilot-service`:

```bash
REDIS_URL=rediss://default:TOKEN@HOST:6379
```

Local dev: omit `REDIS_URL` (defaults to `redis://localhost:6379` via docker compose).

### Copilot tool-routing embedding (Render free tier)

Render free-tier web services have **512MB RAM**. Copilot's optional local embedding model (all-MiniLM-L6-v2 via `spring-ai-transformers`) needs ~90MB ONNX plus JVM heap and can trigger `OutOfMemoryError` at startup.

The blueprint and `application-prod.yml` disable embedding on Render:

```bash
CAREERFLOW_COPILOT_TOOLS_ROUTING_EMBEDDING_ENABLED=false
```

Lexical anchors and conversation stickiness still route tools ([ADR-016](./decisions/ADR-016-hybrid-tool-routing-and-clarification-gate.md)). Local dev keeps embedding enabled by default.

After changing this setting on an existing Render service, **Manual Deploy** `careerflow-copilot-service`.

---

## GitHub Actions

| Workflow | Trigger | Purpose |
|----------|---------|---------|
| [`ci.yml`](../.github/workflows/ci.yml) | PR + push to `main` | Gradle build/test + frontend lint/build |
| [`copilot-redis-test.yml`](../.github/workflows/copilot-redis-test.yml) | Weekly + manual | Redis integration tests (Testcontainers) |
| [`deploy-frontend.yml`](../.github/workflows/deploy-frontend.yml) | Manual | Vercel production deploy |
| [`deploy-backend.yml`](../.github/workflows/deploy-backend.yml) | Manual | Render deploy hooks (4 core services) |

### Required GitHub secrets

| Secret | Used by |
|--------|---------|
| `VERCEL_TOKEN`, `VERCEL_ORG_ID`, `VERCEL_PROJECT_ID` | deploy-frontend |
| `VITE_CLERK_PUBLISHABLE_KEY`, `VITE_API_BASE_URL` | deploy-frontend |
| `RENDER_DEPLOY_HOOK_API_GATEWAY` | deploy-backend |
| `RENDER_DEPLOY_HOOK_USER_SERVICE` | deploy-backend |
| `RENDER_DEPLOY_HOOK_APPLICATION_SERVICE` | deploy-backend |
| `RENDER_DEPLOY_HOOK_COPILOT_SERVICE` | deploy-backend |

Neon, Upstash, and LLM keys are configured in **Render/Vercel dashboards**, not GitHub (unless you choose to wire them through Actions).

---

## Docker images

Shared backend Dockerfile ([`backend/Dockerfile`](../backend/Dockerfile)):

```bash
docker build --build-arg SERVICE=copilot-service -t careerflow/copilot-service:local backend/
```

Frontend nginx image ([`frontend/Dockerfile`](../frontend/Dockerfile)):

```bash
docker build -t careerflow/frontend:local frontend/
```

---

## Kubernetes local demo (`/k8s`)

Full in-cluster stack for offline portfolio demos — **separate from hybrid cloud path**.

### Prerequisites

- [Docker](https://docs.docker.com/get-docker/)
- [kind](https://kind.sigs.k8s.io/)
- [kubectl](https://kubernetes.io/docs/tasks/tools/)

### Quick start

```bash
./k8s/scripts/kind-up.sh
```

Add to `/etc/hosts`:

```
127.0.0.1 app.careerflow.local api.careerflow.local
```

Open:

- SPA: http://app.careerflow.local
- Gateway health: http://api.careerflow.local/actuator/health/readiness

Set `CLERK_ISSUER_URI` in `k8s/config/configmap-env.yaml` and rebuild the frontend with your `VITE_CLERK_PUBLISHABLE_KEY`.

Set copilot LLM key:

```bash
kubectl create secret generic careerflow-secrets -n careerflow \
  --from-literal=GROQ_API_KEY=your-key --dry-run=client -o yaml | kubectl apply -f -
kubectl rollout restart deployment/copilot-service -n careerflow
```

Teardown:

```bash
./k8s/scripts/kind-down.sh
```

See [`k8s/README.md`](../k8s/README.md) for manifest layout.

---

## Render Blueprint

Apply [`render.yaml`](../render.yaml) via Render dashboard (**Blueprints** → sync). Set tunnel-dependent and Neon/Upstash secrets manually after sync.

---

## Vercel

Connect the `frontend/` directory. Build command: `npm run build`. Output: `dist`. SPA rewrites in [`frontend/vercel.json`](../frontend/vercel.json).

---

## Related docs

- [local-development.md](./local-development.md) — day-to-day dev workflow
- [ADR-021](./decisions/ADR-021-deployment-targets-vercel-render-neon-upstash.md) — deployment architecture decision
- [ADR-022](./decisions/ADR-022-clerk-as-identity-provider.md) — Clerk IdP decision
- [roadmap.md](./roadmap.md) — Phase 8 status
