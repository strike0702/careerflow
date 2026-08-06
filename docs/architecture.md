# CareerFlow Architecture

This document describes the **current implemented architecture** of CareerFlow. Planned services and features are explicitly marked.

---

## 1. System Overview

CareerFlow is a microservices-based backend for tracking job applications. It uses:

- **Clerk** for identity and JWT issuance
- **Spring Cloud Gateway** as a single HTTP entry point
- **Independent Spring Boot services** with separate databases
- **Local JWT validation** at each service (OAuth2 Resource Server)

```mermaid
graph TB
    subgraph External
        Client[HTTP Client / Bruno]
    end

    subgraph Infrastructure["Infrastructure (Docker Compose)"]
        PG[(PostgreSQL<br/>:5432)]
        KF[Kafka<br/>:9092]
        RD[(Redis<br/>:6379)]
    end

    subgraph Identity
        Clerk[Clerk hosted IdP]
    end

    subgraph Backend["Backend (Gradle Monorepo)"]
        GW[API Gateway<br/>:9000]
        US[User Service<br/>:8081]
        AS[Application Service<br/>:8083]
        RS[Resume Service<br/>:8082]
        IS[Interview Service<br/>:8084]
        NS[Notification Service<br/>:8085]
        CS[Copilot Service<br/>:8087]
    end

    Client -->|Sign in| Clerk
    Client -->|REST + JWT| GW
    GW --> US
    GW --> AS
    GW --> RS
    GW --> IS
    GW --> CS
    US -->|careerflow_user| PG
    AS -->|careerflow_application| PG
    RS -->|careerflow_resume| PG
    IS -->|careerflow_interview| PG
    NS -->|careerflow_notification| PG
    AS -->|outbox publish| KF
    RS -->|outbox publish| KF
    IS -->|outbox publish| KF
    KF -->|consume| NS
    CS -->|careerflow_copilot| PG
    CS -->|guardrail state| RD
    Clerk -.->|JWKS| US & AS & RS & IS & CS
```

---

## 2. Service Boundaries

Each service owns a bounded context and its database. Services do not share tables or join across databases.

| Service | Responsibility | Does NOT own |
|---------|----------------|--------------|
| **User Service** | User records synced from Clerk JWT; candidate profiles (target roles, salary range, skills) | Job applications, offers, interviews |
| **Application Service** | Job applications, embedded referral info, offers, activity log, dashboard metrics, domain event outbox | User email, name, profile details |
| **Notification Service** | Consumes application domain events; idempotent processing; stub notifications | Applications, user profiles, email delivery (deferred) |
| **Copilot Service** | AI chat/voice orchestration; tool-calling against existing APIs; conversation history | Business domain data (uses Feign + user JWT) |
| **API Gateway** | Path-based routing, JWT passthrough | Business logic, authentication |

### Application Service internal structure

Feature-based packages (not layer-based):

```
application-service/
├── application/   web, service, repository, model, dto
├── offer/         web, service, repository, model, dto
├── activity/      web, service, repository, model, dto
├── events/        outbox, publisher, mapping
└── shared/        security, exception, mapper
```

JPA entities do **not** use bidirectional relationships. `Offer` and `Activity` store `applicationId` and are loaded via separate repository queries.

### Copilot guardrail state (Redis)

Copilot-service stores **ephemeral guardrail state** in Redis (not PostgreSQL). See [ADR-013](./decisions/ADR-013-redis-distributed-copilot-guardrails.md).

| Store | Key pattern | Purpose |
|-------|-------------|---------|
| Rate limiter | `copilot:rl:{jwt.sub}` | Per-user sliding window (default 8 chat req/min) |
| Idempotency | `copilot:idem:{userId}:{tool}:{key}` | Write-tool duplicate suppression |
| Confirmation | `copilot:confirm:{token}` | Human-in-the-loop write approval tokens |
| Action session | `copilot:action-session:v3:{userId}:{conversationId}` | Multi-turn write slot filling; local date/time slots (ADR-017, ADR-018) |
| LLM quota (RPM) | `copilot:llm:{provider}:rpm` | Application-wide upstream LLM calls/min |
| LLM quota (RPD) | `copilot:llm:{provider}:rpd:{yyyyMMdd}` | Application-wide daily LLM call budget |
| LLM cooldown | `copilot:llm:{provider}:cooldown` | Cluster-wide backoff after provider 429 |

See also [ADR-014](./decisions/ADR-014-application-level-llm-quota-governance.md) for LLM quota enforcement at the provider boundary.

Configuration: `careerflow.copilot.guardrails.store` (`redis` default, `memory` for tests). Redis connection: `REDIS_HOST` / `REDIS_PORT` (defaults `localhost:6379`).

---

## 3. Request Flow

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant Gateway as API Gateway (9000)
    participant Service as Business Service
    participant DB as PostgreSQL

    Client->>Gateway: GET /api/v1/applications<br/>Authorization: Bearer JWT
    Note over Gateway: Match route predicate<br/>No JWT validation
    Gateway->>Service: Forward request + Authorization header
    Note over Service: Fetch/cache JWKS from Clerk<br/>Validate signature, expiry, issuer
    Note over Service: Extract jwt.sub as userId
    Service->>DB: SELECT ... WHERE user_id = :sub
    DB-->>Service: Rows
    Service-->>Gateway: JSON response
    Gateway-->>Client: HTTP 200
```

### Correlation ID propagation (Phase 3)

Every request carries an `X-Request-ID` header:

1. **Gateway** generates a UUID if the client omits the header, forwards it downstream, and echoes it on the response.
2. **Business services** bind the value to SLF4J MDC (`requestId`) for structured logging.
3. **Error responses** include `requestId` in RFC 7807 `ProblemDetail` payloads.

See [ADR-007](./decisions/ADR-007-correlation-id-via-x-request-id.md).

### Gateway routing

| Route ID | Path | Upstream |
|----------|------|----------|
| user-service | `/api/v1/users/**` | `localhost:8081` |
| application-service | `/api/v1/applications/**` | `localhost:8083` |
| resume-service | `/api/v1/resumes/**` | `localhost:8082` (planned) |
| interview-service | `/api/v1/interviews/**` | `localhost:8084` (planned) |
| copilot-service | `/api/v1/copilot/**` | `localhost:8087` |

---

## 4. Authentication Flow

```mermaid
sequenceDiagram
    participant Client
    participant Clerk
    participant Service

    Client->>Clerk: Sign in (hosted UI / Google)
    Clerk-->>Client: session JWT

    Client->>Service: API call with Bearer token
    Service->>Clerk: GET /.well-known/jwks.json (cached via issuer-uri)
    Note over Service: Verify RS256 signature<br/>Check exp, iss claims
    Service-->>Client: Authorized response
```

### Registration and social login

Self-registration and Google login are handled by Clerk's hosted UI; the SPA opens Clerk modals via `AuthProvider` and never collects a password directly.

```mermaid
sequenceDiagram
    participant SPA
    participant Clerk
    participant US as User Service

    SPA->>Clerk: openSignIn() / openSignUp()
    Clerk->>SPA: Hosted modal (Email + Google)
    Note over Clerk: Session token includes<br/>metadata from public_metadata
    Clerk-->>SPA: Session JWT via getToken()
    SPA->>US: GET /api/v1/users/me
    Note over US: getOrSyncUser — lazy-creates User + CandidateProfile
    US-->>SPA: User DTO
```

Key points:

- **Registration UI** is Clerk's hosted modal, triggered from `AuthLanding`. No custom signup form in the SPA.
- **Google sign-in** configured in Clerk Dashboard.
- **Default role:** absent `metadata.role` → `CANDIDATE` in `UserService`. Set `public_metadata.role = "ADMIN"` for admins.
- See [ADR-022](./decisions/ADR-022-clerk-as-identity-provider.md).

### Frontend profile completion nudge

After login, the dashboard may show a dismissible **Complete your profile** banner when the candidate profile has no target role or no skill yet. Users can dismiss the banner (stored per user in `localStorage`) or follow the link to `/profile`. The dashboard and rest of the app remain accessible regardless of profile completeness — no route gate is enforced. This is client-side only; no new backend endpoint or schema was introduced.

### Frontend Copilot dock

The authenticated shell (`AppLayout`) mounts a right-rail **Copilot dock** on desktop (`lg+`) and a Sheet + FAB on smaller viewports. See [ADR-015](./decisions/ADR-015-copilot-session-scoping-and-dock-layout.md).

| Concern | Behavior |
|---------|----------|
| Active chat session | `sessionStorage` pointer keyed by JWT `sub`; 60-minute idle TTL |
| Persisted history | PostgreSQL via copilot-service; browsable on `/copilot` |
| Dock width | User-resizable (320–640px); persisted in `localStorage` |
| Dock visibility | Fully closable; toggle in header or `Cmd/Ctrl + /`; open state persisted |

Conversation rows are never deleted by session expiry — only the tab-local pointer is cleared.

### Token claims used

| Claim | Usage |
|-------|-------|
| `sub` | Primary user identifier; stored as `userId` in application-service |
| `email`, `given_name`, `family_name` | User sync in user-service (not stored in application-service) |
| `metadata.role` | Mapped to Spring authorities (`ROLE_CANDIDATE`, `ROLE_ADMIN`) via `ClerkRoleConverter` |

---

## 5. JWT Validation

Each business service configures:

```yaml
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: ${CLERK_ISSUER_URI:https://CHANGE-ME.clerk.accounts.dev}
```

Validation happens **locally** using Clerk's public keys (JWKS discovery via issuer-uri). Services do not call Clerk's token introspection endpoint on every request.

`SecurityConfig` in each service:

- Disables CSRF (stateless API)
- Permits `/actuator/health` and `/actuator/info` without auth
- Requires authentication for all other endpoints
- Registers shared `ClerkRoleConverter` to map `metadata.role` to `GrantedAuthority`

**Note:** `@EnableMethodSecurity` is enabled, but controllers do not yet use `@PreAuthorize("hasRole('CANDIDATE')")`. Any valid JWT can call authenticated endpoints.

---

## 6. Ownership and Multi-Tenancy

CareerFlow is a single-user-per-account system. Data isolation is enforced by scoping every query to the JWT subject.

```mermaid
flowchart LR
    JWT[JWT sub claim] --> Controller["@AuthenticationPrincipal Jwt"]
    Controller --> Service["Service layer"]
    Service --> Repo["Repository<br/>findByIdAndUserId(...)"]
    Repo --> DB[(Filtered rows)]
```

**Application Service rule:** If a resource exists but belongs to another user, return **404 Not Found** — not 403 Forbidden. This avoids leaking resource existence.

Clients must **never** send `userId` in request bodies. Ownership is derived exclusively from the JWT.

---

## 7. Database Ownership

Single PostgreSQL instance, multiple logical databases (database-per-service pattern):

```
PostgreSQL :5432
├── careerflow_user        → User Service
├── careerflow_application → Application Service (Flyway)
├── careerflow_resume      → Planned
├── careerflow_interview   → Planned
├── careerflow_notification → Notification Service (Flyway)
├── careerflow_copilot      → Copilot Service (Flyway)
```

### User Service schema (Flyway-managed)

- `users` — id (Clerk sub), email, name, role
- `candidate_profiles` — target roles, salary range, skills
- `candidate_skills` — element collection join table

Flyway migrations: `V1__create_users.sql`, `V2__create_candidate_profiles.sql`

### Application Service schema (Flyway-managed)

| Table | Purpose |
|-------|---------|
| `applications` | Job applications + embedded referral columns + `@Version` |
| `offers` | One offer per application (`application_id` UNIQUE) |
| `activities` | Audit trail; indexed by `user_id` and `application_id` |

---

## 8. Communication Between Services

**Synchronous:** No inter-service HTTP calls are implemented.

- Application Service dashboard computes `activeInterviews` from application status (`INTERVIEW`), not from Interview Service.
- No OpenFeign clients exist in the codebase.

**Asynchronous (Phase 5):** Application Service publishes domain events to Kafka via a **transactional outbox**. Notification Service consumes events and logs stub notifications (email/in-app deferred).

```mermaid
sequenceDiagram
    participant Client
    participant AppSvc as Application Service
    participant DB as careerflow_application
    participant Outbox as Outbox Poller
    participant Kafka as Kafka
    participant Notif as Notification Service

    Client->>AppSvc: POST /applications
    AppSvc->>DB: INSERT application + activity + outbox (same TX)
    AppSvc-->>Client: HTTP 201
    Outbox->>DB: SELECT pending outbox rows
    Outbox->>Kafka: publish JSON envelope
    Kafka->>Notif: consume event
    Notif->>Notif: idempotency check + stub log
```

| Topic | Purpose |
|-------|---------|
| `careerflow.application.events` | Application domain events |
| `careerflow.application.events.DLT` | Poison messages after retry exhaustion |

Events carry `X-Request-ID` in metadata and Kafka headers for log correlation across hops. See [ADR-009](./decisions/ADR-009-kafka-event-driven-architecture.md).

**Planned:** Interview Service active interview count via Feign; Resume Service integration (Phase 6).

---

## 9. Design Rationale

### Why Clerk?

- Hosted OAuth2/OIDC — no local IdP container or tunnel
- JWKS-based JWT validation via `issuer-uri` (standard, offline-capable for cached keys)
- Dashboard-managed registration, Google sign-in, and role metadata
- Demonstrates real-world SaaS identity integration

### Why each service owns its database?

- **Loose coupling:** Services evolve schemas independently
- **Clear boundaries:** No shared-table anti-pattern
- **Security:** Application Service never stores PII it doesn't need
- **Scalability path:** Databases can be split to separate instances later

Trade-off: no cross-service JOINs; aggregation requires API calls or eventual consistency (events).

### Why Flyway?

- Version-controlled, reviewable schema changes
- Reproducible environments (dev, CI, prod)
- Both services use Flyway with Hibernate `ddl-auto: validate`

### Why JWT `sub` as ownership boundary?

- **Single source of truth** for identity (Clerk)
- **Stateless services** — no session store
- **IDOR prevention** — every query filtered by authenticated subject
- **No trusted client input** — `userId` never accepted from request body

---

## 10. Error Handling

All services return RFC 7807 `ProblemDetail` responses via a shared `GlobalExceptionHandler` in `shared-common`:

| Condition | HTTP Status | `detail` |
|-----------|-------------|----------|
| Resource not found / wrong owner | 404 | Safe message (e.g. "Application not found") |
| Validation failure (`@Valid`) | 400 | Field-level validation summary |
| Missing/invalid JWT | 401 | Spring Security default |
| Unexpected server error | 500 | "An unexpected error occurred" (no stack traces) |

Every error includes `status`, `title`, `detail`, and `requestId` (from MDC).

The API Gateway uses a reactive `ErrorWebExceptionHandler` with the same shape.

---

## 11. Observability & Operations

| Capability | Implementation |
|------------|----------------|
| Correlation IDs | `X-Request-ID` header; MDC `requestId` |
| Access logging | Method, path, status, duration — no auth headers or bodies |
| Structured logging | JSON in `prod` profile; plain text in `dev` |
| Health probes | `/actuator/health/liveness`, `/actuator/health/readiness` |
| Metrics | `/actuator/prometheus` (Micrometer) |
| Configuration | Spring profiles (`dev`, `prod`); env-var overrides |

Shared module: `backend/shared-common/`

---

## 12. Testing Architecture

Application Service and User Service tests use:

- `@SpringBootTest` with `test` profile
- H2 in-memory database (`MODE=PostgreSQL`)
- Mock `JwtDecoder` for security tests
- `@AutoConfigureMockMvc` for HTTP-level ownership and error-format tests

Flyway is disabled in tests; Hibernate `create-drop` builds schema from entities.

| Module | Tests |
|--------|-------|
| application-service | 8 (repository, service, security) |
| user-service | 7 (repository, service, security) |

---

## 13. Related Documents

- [project-status.md](./project-status.md) — implementation checklist
- [api-overview.md](./api-overview.md) — endpoint reference
- [decisions/](./decisions/) — Architecture Decision Records
- [technical-debt.md](./technical-debt.md) — known gaps
