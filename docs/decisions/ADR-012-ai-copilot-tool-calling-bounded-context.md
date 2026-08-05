# ADR-012: AI Copilot as a Tool-Calling Bounded Context

## Status

Accepted

## Context

CareerFlow needs an AI copilot with chat and voice that can answer questions about the user's job search and perform actions (create applications, update status, schedule interviews). The copilot must not bypass existing security boundaries or grant the LLM direct database access.

## Decision

Introduce **copilot-service** (`:8087`) as a dedicated bounded context with database `careerflow_copilot`:

1. **LLM as planner only** — the model emits structured tool calls (name + JSON arguments). It never receives database credentials or SQL access.
2. **Tool executor** — a backend component validates tool arguments and invokes existing CareerFlow REST endpoints via OpenFeign, forwarding the end-user's JWT (`Authorization: Bearer`) and `X-Request-ID`.
3. **Ownership unchanged** — downstream services continue to scope data by `jwt.sub`. Tool definitions never accept `userId`.
4. **Human-in-the-loop for writes** — read tools auto-execute; write tools require explicit user confirmation before execution.
5. **Provider abstraction** — LLM provider (Gemini default, Groq optional) and speech-to-text (Groq Whisper via backend proxy) are swappable via configuration. See [ADR-020](./ADR-020-server-side-speech-to-text.md).
6. **No domain events initially** — copilot mutations flow through existing service APIs and their existing outbox/activity mechanisms.

Voice input uses browser `MediaRecorder` → `POST /api/v1/copilot/stt` (Groq Whisper) → composer → same SSE chat endpoint as typed messages. See [ADR-020](./ADR-020-server-side-speech-to-text.md). No backend WebSocket in v1.

## Consequences

- Adds Spring AI, OpenFeign, and Resilience4j dependencies to copilot-service.
- Adds gateway route `/api/v1/copilot/**`.
- Free-tier LLM rate limits require circuit breaker and graceful degradation.
- Conversation history is stored separately; business data remains in existing service databases.
- Prompt injection can influence tool *selection* but cannot escalate scope beyond the user's JWT.

## Alternatives Considered

- **Text-to-SQL / RAG over database** — rejected due to IDOR risk and bypass of validation/audit.
- **Embed copilot in API Gateway or application-service** — rejected; violates service isolation and mixes LLM latency with CRUD domains.
- **Direct Kafka events from copilot** — deferred; existing service APIs already emit events on mutation.
