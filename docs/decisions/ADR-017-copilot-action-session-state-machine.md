# ADR-017: Copilot ActionSession State Machine

**Status:** Accepted  
**Date:** 2026-08

## Context

Multi-turn write actions (for example “schedule Groww interview on Friday”, then “its at 3pm”) failed when the model asked for missing fields in prose instead of calling tools. `PendingToolCall` was only persisted after a partial write tool call; free-text clarifications left no backend state. The next turn routed only on the latest message (“3pm”), dropped write tools, and the model correctly reported it could not mutate data.

State derived from model behavior is a defect class, not an edge case.

## Decision

1. **ActionSession** replaces `PendingToolCall` with a backend-owned session (`ActionSessionManager`, Redis key `copilot:action-session:v2:{user}:{conv}`, 15 min TTL).
2. **Declarative SlotCatalog** defines `SlotSpec` per mutating tool (kind, question, enum synonyms, resolver tool).
3. **SlotExtractionLadder** fills slots in order: deterministic extractors → forced tool call → structured extraction → resolver reads.
4. **Invariants I1–I5**: session tool pinning, backend-only clarification text, prose interception, capability-denial retry, session-first continuation.
5. **Forced tool selection** via `LlmCompletionRequest.forcedToolName` (Spring AI `toolNames` restriction; best-effort on provider).
6. **WriteActionCoordinator** owns session merge, gate evaluation, and confirmation emission; `AgentOrchestrator` coordinates phases only.

> **Note (2026-08):** Clarification-slot detail using `scheduledAt-time-of-day` and midnight sentinels is **superseded by [ADR-018](./ADR-018-copilot-temporal-slot-model.md)**. ActionSession ownership, slot ladder, and invariants I1–I5 remain accepted.

## Consequences

- Extra LLM calls only when deterministic stages leave gaps.
- Redis key version bump avoids v1 payload deserialization failures.
- Orchestrator logic moves into session/slots/guard packages; tests use dialogue scenario harness.
- ADR-016 clarification decisions (items 3–4) are superseded; hybrid routing (items 1–2) remains accepted.

## Alternatives rejected

- More keyword heuristics on the latest user message only.
- Always-on classifier LLM call per turn.
- LLM-authored clarification questions.
