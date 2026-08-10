# CareerFlow Setup Guide

> **See also:** [Documentation hub](./README.md) · [Local development](./local-development.md) · [Deployment](./deployment.md)

This guide walks through setting up the local Docker environment, configuring PostgreSQL databases, configuring Clerk authentication, and running the CareerFlow microservices ecosystem.

---

## 1. Prerequisites

- Docker & Docker Compose
- Java 21
- Node.js 20+
- A [Clerk](https://clerk.com/) account (free tier)

---

## 2. Infrastructure (Docker Compose)

CareerFlow relies on a shared Docker network and single PostgreSQL instance running multiple logical databases, plus Kafka and Redis.

```bash
cd infrastructure && docker compose up -d
```

Databases created on first Postgres start (`infrastructure/postgres/init.sql`):

```sql
CREATE DATABASE careerflow_user;
CREATE DATABASE careerflow_application;
CREATE DATABASE careerflow_resume;
CREATE DATABASE careerflow_interview;
CREATE DATABASE careerflow_notification;
CREATE DATABASE careerflow_copilot;
```

Services started:

| Service | Port | Purpose |
|---------|------|---------|
| PostgreSQL | 5432 | All service databases |
| Kafka | 9092 | Event bus |
| Kafka UI | 8086 | Topic inspection |
| Redis | 6379 | Copilot guardrails |

---

## 3. Clerk Setup

Authentication is handled by **Clerk** (hosted IdP). See [ADR-022](./decisions/ADR-022-clerk-as-identity-provider.md).

### Dashboard configuration

1. Create a Clerk application.
2. Enable **Email** and **Google** sign-in methods.
3. Under **Sessions → Customize session token**, set claims to:
   ```json
   {
     "email": "{{user.primary_email_address.email_address}}",
     "given_name": "{{user.first_name}}",
     "family_name": "{{user.last_name}}",
     "metadata": "{{user.public_metadata}}"
   }
   ```
   Save, then sign out and sign in again so backend receives updated claims.
4. Under **Domains**, add allowed origins:
   - `http://localhost:5173` (local Vite dev)
   - Your Vercel production URL (when deployed)
5. Copy the **Publishable key** → `VITE_CLERK_PUBLISHABLE_KEY` in `frontend/.env.development`
6. Copy the **Frontend API URL** (e.g. `https://your-instance.clerk.accounts.dev`) → `CLERK_ISSUER_URI` in backend env

### Roles

- New users receive `public_metadata.role = "CANDIDATE"` automatically via the `user.created` Clerk webhook (see **Webhook** below).
- Backend also defaults to `CANDIDATE` when the JWT claim is absent (defense in depth).
- Admin: in Clerk Dashboard go to **Users → [user] → Public metadata** and set:
  ```json
  {"role": "ADMIN"}
  ```
  Do this **before** the user's first sign-in, or the webhook will have already assigned `CANDIDATE`.
- After webhook updates metadata, user must **sign out and sign in** (or wait for session refresh) for the JWT to include `"metadata": {"role": "CANDIDATE"}`.

### Webhook (default role assignment)

`user-service` exposes `POST /api/v1/users/webhooks/clerk`. Clerk calls this on `user.created` to set `public_metadata.role = "CANDIDATE"`.

1. Clerk Dashboard → **Webhooks → Add endpoint**
2. Subscribe to **`user.created`**
3. Endpoint URL must include the full path (not ngrok root `/`):
   - **Local (via ngrok → api-gateway):** `https://<ngrok-host>/api/v1/users/webhooks/clerk`
   - Example: `https://pacific-strategic-subfloor.ngrok-free.dev/api/v1/users/webhooks/clerk`
   - **Render:** `https://<api-gateway-host>/api/v1/users/webhooks/clerk`
   - If Clerk shows `POST / 404` in ngrok, the endpoint URL in Clerk Dashboard is missing `/api/v1/users/webhooks/clerk`.
4. Copy **Signing secret** → `CLERK_WEBHOOK_SIGNING_SECRET`
5. Clerk Dashboard → **API Keys** → copy **Secret key** → `CLERK_SECRET_KEY` (user-service only; never expose to frontend)
6. Set both in `backend/.env` (or Render env on `careerflow-user-service`), restart user-service

Existing users created before the webhook was configured still have empty `public_metadata`. Set role manually in Clerk Dashboard or delete and re-register.

### Data migration note

Clerk user IDs (`user_xxx`) differ from legacy Keycloak UUIDs. Wipe local Postgres volumes and re-register after migrating from Keycloak.

---

## 4. Backend Services

```bash
cd backend && ./gradlew clean build

# Separate terminals:
./gradlew :api-gateway:bootRun
./gradlew :user-service:bootRun
./gradlew :application-service:bootRun
./gradlew :resume-service:bootRun
./gradlew :interview-service:bootRun
./gradlew :notification-service:bootRun
./gradlew :copilot-service:bootRun
```

Set `CLERK_ISSUER_URI` in each service's environment (or `backend/.env`).

For **copilot-service**, also set `REDIS_URL` (defaults to `redis://localhost:6379`), and at least one LLM key: `GROQ_API_KEY` or `GEMINI_API_KEY` with optional `COPILOT_LLM_PROVIDER=groq`. See [local-development.md](./local-development.md#3-environment-variables).

---

## 5. Frontend

```bash
cd frontend
cp .env.example .env.development
# Edit VITE_CLERK_PUBLISHABLE_KEY with your Clerk publishable key
npm install
npm run dev
```

Open `http://localhost:5173`, sign in via Clerk, and verify `/api/v1/users/me` returns your profile.

---

## 6. API Testing (Bruno)

Clerk has no password-grant token endpoint. See [`bruno/Auth/README.md`](../bruno/Auth/README.md) for copying a session token from browser DevTools into the collection `authToken` variable.

---

## Related docs

- [Documentation hub](./README.md) — all docs indexed by role
- [local-development.md](./local-development.md) — day-to-day workflow and env vars
- [deployment.md](./deployment.md) — hybrid cloud deploy
- [ADR-022](./decisions/ADR-022-clerk-as-identity-provider.md) — Clerk decision
