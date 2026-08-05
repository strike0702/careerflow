# ADR-014: Application-Level LLM Quota Governance

**Status:** Accepted  
**Date:** 2026-07

## Context

Copilot-service calls a shared upstream LLM provider (Groq or Gemini) using a single organization API key. Provider free-tier limits apply at the **account** level (e.g. Groq `llama-3.3-70b-versatile`: 30 RPM, 1,000 RPD, 12K TPM).

The existing per-user chat rate limiter ([ADR-013](./ADR-013-redis-distributed-copilot-guardrails.md)) caps HTTP `POST /chat` requests per JWT subject. That provides fairness but not capacity protection:

- One user at 20 chat req/min × up to 3 LLM calls/turn ≈ **60 upstream calls/min** against a **30 RPM** org budget
- Daily org budget (~1,000 RPD) can be exhausted in ~20 minutes by a single active user

Per-user limiting and org-level quota are different concerns and both are required.

Alternatives considered:

| Option | Verdict |
|--------|---------|
| Global cap on chat HTTP requests only | Coarse; wastes budget (turns use 2–3 LLM calls) |
| Reserve whole turn budget upfront | Never fails mid-turn but wastes ~⅓ of quota |
| **Quota at `LlmProvider` boundary** | Exact 1:1 with provider semantics; chosen |
| TPM tracking | Correct but needs token accounting; deferred |

## Decision

1. Add **`LlmQuota`** enforced inside **`QuotaLimitedLlmProvider`**, between `ResilientLlmProvider` and `SpringAiLlmProvider`.
2. Track **RPM + RPD** in Redis (cluster-wide), provider-scoped keys:
   - `copilot:llm:{provider}:rpm` — ZSET sliding 60s window
   - `copilot:llm:{provider}:rpd:{yyyyMMdd}` — daily counter (UTC)
   - `copilot:llm:{provider}:cooldown` — set on upstream 429
3. **Atomic acquire** via Lua: check cooldown → trim window → check RPD → check RPM → consume both.
4. **Bounded wait** (default 2s): at 30 RPM slots free every ~2s; reject only after wait timeout.
5. **Failure policy:**
   - Quota exhausted / wait timeout → `CopilotLlmException.PROVIDER_RATE_LIMIT`
   - Daily budget exhausted → pre-flight check in `ChatController` returns HTTP **429** before SSE opens
   - Redis unavailable → degrade to per-JVM Resilience4j `RateLimiter` (RPM only)
   - Upstream 429 → set cluster-wide cooldown from `Retry-After` header (default 5s)
   - Network failure before provider response → refund consumed slot
   - Synthesis step throttled (`PROVIDER_RATE_LIMIT` / `CIRCUIT_OPEN`) → `AgentOrchestrator` completes turn with context-aware static fallback message instead of SSE error (plan/re-plan throttling unchanged)
6. **Per-user chat limit** lowered from 20 → **8 req/min** so multiple concurrent users share the 30 RPM org budget without one user monopolizing capacity.
7. Provider quota config under `careerflow.copilot.groq.quota` / `gemini.quota`.

## Consequences

**Positive:**

- Shared Groq/Gemini org quota protected across all users and pods
- Each upstream attempt consumes exactly one slot
- Provider 429 signals propagate cluster-wide via cooldown key
- Observable via Prometheus: `copilot.llm.quota.acquired`, `.waited`, `.rejected{reason}`, `copilot.guardrails.redis.degraded{component=llm-quota}`

**Negative:**

- Mid-turn quota rejection still possible on plan/re-plan steps; synthesize-step throttling after tool execution is mitigated by static fallback (write may already have executed)
- Degraded mode (Redis down) lacks RPD enforcement
- TPM not tracked; long prompts may hit provider TPM before our RPM cap

**Follow-up:**

- TPM accounting from `ChatResponse` usage metadata
- Configurable per-user limits derived from active user count
