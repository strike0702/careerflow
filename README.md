# CareerFlow

**Identity-aware job application tracker** — Spring Boot microservices, React SPA, AI copilot, and event-driven backend patterns built for portfolio and interview review.

![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3.3](https://img.shields.io/badge/Spring%20Boot-3.3-brightgreen)
![React](https://img.shields.io/badge/React-19-61dafb)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue)
![Clerk](https://img.shields.io/badge/Auth-Clerk-purple)

Track applications, referrals, offers, resumes, interview rounds, and career activity in one place — with JWT-scoped data ownership, database-per-service isolation, and a production-style cloud deployment path.

---

## Live demo

| | |
|---|---|
| **Frontend** | [https://your-app.vercel.app](https://your-app.vercel.app) *(replace with your Vercel URL)* |
| **API Gateway** | [https://your-api-gateway.onrender.com](https://your-api-gateway.onrender.com) *(replace with Render URL)* |

> **Portfolio note:** The cloud demo runs core services on Render + Neon. **Resume** and **Interview** services run on the developer machine and are reached via HTTP tunnels — they require the laptop and tunnels to be active. See [Hybrid tunneling](docs/deployment.md#hybrid-tunneling).

---

## Features

| Area | Highlights |
|------|------------|
| **Authentication** | Clerk OAuth2/OIDC — email + Google; JWT `sub` as ownership boundary |
| **Applications** | Full pipeline CRUD, status workflow, offers, activity timeline, dashboard metrics |
| **Resumes** | Versioned resume metadata, primary flag, parse status (local service) |
| **Interviews** | Schedule rounds, outcomes, retrospectives, stats (local service) |
| **AI Copilot** | SSE chat, tool-calling against existing APIs, voice STT, write confirmations |
| **Events** | Kafka + transactional outbox; notification consumer (stub) |
| **Frontend** | React + Vite SPA — dashboard, applications, resumes, copilot dock, profile |
| **Deployment** | Vercel + Render + Neon + Upstash; GitHub Actions CI; optional `/k8s` local demo |

---

## Screenshots

Paste PNGs into [`docs/assets/screenshots/`](docs/assets/screenshots/README.md) using the filenames below.

### Dashboard

<!-- Add: docs/assets/screenshots/dashboard.png -->
![Dashboard — pipeline metrics and recent activity](docs/assets/screenshots/dashboard.png)

### Applications

<!-- Add: docs/assets/screenshots/applications.png -->
![Applications — list, filters, and pagination](docs/assets/screenshots/applications.png)

### Application detail

<!-- Add: docs/assets/screenshots/application-detail.png -->
![Application detail — interviews tab, offer, and activity](docs/assets/screenshots/application-detail.png)

### Resumes

<!-- Add: docs/assets/screenshots/resumes.png -->
![Resumes — version list and primary resume](docs/assets/screenshots/resumes.png)

### AI Copilot

<!-- Add: docs/assets/screenshots/copilot.png -->
![Copilot — chat, tool calls, and voice input](docs/assets/screenshots/copilot.png)

### Profile

<!-- Add: docs/assets/screenshots/profile.png -->
![Profile — candidate skills and target roles](docs/assets/screenshots/profile.png)

### Sign in

<!-- Add: docs/assets/screenshots/auth.png -->
![Auth — Clerk sign-in and landing](docs/assets/screenshots/auth.png)

---

## Architecture

```mermaid
graph TB
    subgraph Client
        SPA[React SPA<br/>Vercel / localhost:5173]
    end

    subgraph Identity
        Clerk[Clerk hosted IdP]
    end

    subgraph Cloud["Cloud — Render + Neon + Upstash"]
        GW[API Gateway :9000]
        US[User Service :8081]
        AS[Application Service :8083]
        CS[Copilot Service :8087]
        Neon[(Neon PostgreSQL)]
        Redis[(Upstash Redis)]
    end

    subgraph Local["Local — laptop + tunnels"]
        RS[Resume Service :8082]
        IS[Interview Service :8084]
        NS[Notification Service :8085]
        PG[(Local PostgreSQL)]
        KF[Kafka :9092]
    end

    SPA -->|Bearer JWT| GW
    SPA -->|Sign in| Clerk
    GW --> US
    GW --> AS
    GW --> CS
    GW -->|tunnel URL| RS
    GW -->|tunnel URL| IS
    US --> Neon
    AS --> Neon
    CS --> Neon
    CS --> Redis
    RS --> PG
    IS --> PG
    NS --> PG
    AS -->|outbox| KF
    RS -->|outbox| KF
    IS -->|outbox| KF
    KF --> NS
    Clerk -.->|JWKS| US & AS & CS & RS & IS
```

**Request flow:** Client signs in with Clerk → obtains session JWT → calls API Gateway → gateway routes to the target service → service validates JWT locally and scopes data to `jwt.sub`.

Full design: [docs/architecture.md](docs/architecture.md)

---

## Technology stack

| Layer | Technology |
|-------|------------|
| **Backend** | Java 21, Spring Boot 3.3, Spring Security 6, Spring Data JPA, Spring Cloud Gateway |
| **Frontend** | React 19, TypeScript, Vite, TanStack Query, shadcn/ui, Recharts |
| **Identity** | Clerk (OAuth2/OIDC, JWKS validation) |
| **Data** | PostgreSQL 16, Flyway, database-per-service |
| **Events** | Apache Kafka (KRaft), transactional outbox |
| **AI** | Groq / Gemini LLMs, Groq Whisper STT, Redis guardrails |
| **Inter-service** | OpenFeign (sync validation + copilot tools) |
| **Observability** | Correlation IDs, RFC 7807 errors, Prometheus, health probes |
| **Cloud** | Vercel, Render, Neon, Upstash; Cloudflare/ngrok tunnels |
| **Build / CI** | Gradle 8.10 multi-module, GitHub Actions |
| **API testing** | Bruno (OpenCollection) |

---

## Repository structure

```
CareerFlow/
├── README.md
├── render.yaml                       # Render Blueprint (4 cloud services)
├── backend/                          # Gradle monorepo
│   ├── shared-common/                # Correlation IDs, exceptions, Clerk roles
│   ├── shared-events/                # Domain event contracts
│   ├── api-gateway/                  # :9000 — routing only
│   ├── user-service/                 # :8081
│   ├── application-service/          # :8083
│   ├── resume-service/               # :8082
│   ├── interview-service/            # :8084
│   ├── notification-service/         # :8085
│   └── copilot-service/              # :8087
├── frontend/                         # React SPA (Vite, :5173)
├── infrastructure/                   # Docker Compose — Postgres, Kafka, Redis
├── k8s/                              # Kind/Minikube local full-stack demo
├── bruno/                            # API test collection
└── docs/                             # Documentation hub → docs/README.md
```

---

## Quick start

### Prerequisites

JDK 21 · Node.js 20+ · Docker Compose v2 · [Clerk](https://clerk.com/) dev instance

### 1. Infrastructure

```bash
cd infrastructure && docker compose up -d
```

### 2. Backend (separate terminals)

```bash
cd backend
./gradlew :api-gateway:bootRun
./gradlew :user-service:bootRun
./gradlew :application-service:bootRun
./gradlew :resume-service:bootRun
./gradlew :interview-service:bootRun
./gradlew :notification-service:bootRun
./gradlew :copilot-service:bootRun
```

Set `CLERK_ISSUER_URI` (and copilot keys if using AI features). See [setup-guide.md](docs/setup-guide.md).

### 3. Frontend

```bash
cd frontend
cp .env.example .env.development   # set VITE_CLERK_PUBLISHABLE_KEY
npm install && npm run dev
```

Open **http://localhost:5173** · API via gateway **http://localhost:9000**

Full walkthrough: [docs/setup-guide.md](docs/setup-guide.md) · Day-to-day: [docs/local-development.md](docs/local-development.md)

---

## Cloud deployment

Hybrid portfolio stack: Vercel (SPA) + Render (gateway + 4 services) + Neon (Postgres) + Upstash (Redis). Resume/interview stay local with HTTP tunnels.

Guide: [docs/deployment.md](docs/deployment.md)

---

## Documentation

| Document | Purpose |
|----------|---------|
| [**docs hub**](docs/README.md) | Start here — all docs indexed by role |
| [architecture.md](docs/architecture.md) | System design, security, events |
| [api-overview.md](docs/api-overview.md) | REST + Copilot API reference |
| [project-status.md](docs/project-status.md) | Implementation checklist |
| [roadmap.md](docs/roadmap.md) | Phase history and follow-ups |
| [technical-debt.md](docs/technical-debt.md) | Deferred improvements |
| [decisions/](docs/decisions/) | Architecture Decision Records |

---

## Roadmap summary

| Phase | Focus | Status |
|-------|-------|--------|
| 1 | Identity & User Service | ✅ |
| 2 | Application Service | ✅ |
| 3 | Observability & production readiness | ✅ |
| 4 | Frontend MVP | ✅ |
| 4.1 | Self-service registration & onboarding | ✅ |
| 5 | Event-driven architecture (Kafka) | ✅ |
| 6 | Resume & Interview management | ✅ |
| 7 | AI Copilot | ✅ |
| 8 | Deployment (CI, Docker, hybrid cloud, k8s) | ✅ portfolio scope |

Follow-ups (monitoring, auto-deploy): [docs/roadmap.md](docs/roadmap.md)

---

## License

Not specified.
