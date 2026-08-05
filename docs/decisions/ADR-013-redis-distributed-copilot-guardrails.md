# ADR-013: Redis for Distributed Copilot Guardrail State

**Status:** Accepted  
**Date:** 2026-07

## Context

Copilot-service enforces three request-scoped guardrails:

1. **Per-user chat rate limiting** (sliding window, JWT `sub`)
2. **Write-tool idempotency** (prevent duplicate mutations)
3. **Human-in-the-loop confirmation tokens** (write tools require explicit user confirmation)

Initial implementations used in-process `ConcurrentHashMap` stores. That approach has three problems:

- **Memory growth:** inactive user entries are never evicted from the rate-limiter map
- **Horizontal scaling:** N replicas multiply the effective rate limit (each pod tracks its own window)
- **Correctness under load balancing:** confirmation tokens minted on pod A are invisible to pod B; idempotency used check-then-act semantics that are racy even in a single JVM

Alternatives considered:

| Option | Verdict |
|--------|---------|
| **Caffeine cache with TTL** | Fixes memory leak locally; does not fix cross-pod correctness |
| **Scheduled in-memory sweeps only** | Same — single-instance only |
| **Bucket4j + Redis** | Valid; heavier abstraction for three small stores |
| **PostgreSQL advisory locks / temp tables** | Violates “copilot DB stores conversations, not ephemeral guardrails”; adds DB load on hot path |
| **Redis (Lua + TTL keys)** | Atomic, fast, TTL-based eviction, standard pattern for distributed rate limiting |

## Decision

1. Add **Redis 7** to Docker Compose for ephemeral copilot guardrail state only (no AOF; data is intentionally discardable).
2. Introduce **interfaces** (`RateLimiter`, `IdempotencyGuard`, `ConfirmationStore`) with:
   - **Redis implementations** (default via `careerflow.copilot.guardrails.store=redis`)
   - **In-process rate limiter** (`InProcessRateLimiter`, via `store=memory` or Redis degradation) and **in-memory implementations** for idempotency/confirmation (`store=memory`, used in unit/integration tests)
3. **Key schema** (namespaced):
   - `copilot:rl:{userId}` — ZSET sliding window, 60s window
   - `copilot:idem:{userId}:{toolName}:{key}` — string, `SET NX EX 3600`
   - `copilot:confirm:{token}` — JSON payload, `SET NX EX` + atomic `GETDEL` on consume
4. **Atomicity:**
   - Rate limit: single Lua script (trim → count → add → expire)
   - Idempotency: `SET NX` reserve before dispatch; `DEL` on failure so retries work
   - Confirmation: `GETDEL` so a token can be consumed exactly once cluster-wide
5. **Failure policy (asymmetric by design):**
   - **Rate limiter:** degrade to in-process limiter (`InProcessRateLimiter`) when Redis is unavailable (chat stays up; per-pod limiting is better than none). Increment Micrometer counter `copilot.guardrails.redis.degraded`.
   - **Idempotency + confirmation:** fail closed with HTTP 503 — losing duplicate suppression or token integrity risks duplicate writes in downstream OLTP databases.
6. **Redis client timeout:** `spring.data.redis.timeout=200ms` so a hung broker cannot block the SSE request thread.

Bounded in-process / in-memory implementations retain scheduled sweeps for the fallback/degraded path.

## Consequences

**Positive:**

- Guardrails are correct across multiple copilot-service replicas
- TTL-based eviction removes manual purge logic for Redis-backed stores
- Demonstrates production patterns: Lua atomicity, fail-open vs fail-closed trade-offs, Testcontainers integration tests
- Tests default to `store=memory` (no Docker required for `./gradlew test`)

**Negative:**

- Local dev requires Redis running for copilot-service (`docker compose up redis`)
- Redis becomes a runtime dependency for write-tool flows in production
- Clock skew between app servers and Redis is assumed negligible for the 60s rate window (documented assumption)

**Follow-up:**

- Redis Sentinel/Cluster if copilot-service is deployed multi-AZ with HA requirements
- Consider moving idempotency to downstream services if write volume grows
