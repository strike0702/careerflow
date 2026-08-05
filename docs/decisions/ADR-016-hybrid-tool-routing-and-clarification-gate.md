# ADR-016: Hybrid Tool Routing and Clarification Gate

**Status:** Accepted  
**Date:** 2026-08

## Context

The copilot tool registry grew from 13 to 24 tools to match UI operations. Sending the full schema on every LLM planning call would push input tokens past the Groq free-tier TPM ceiling (~12K). Incomplete user requests (for example “schedule my Google interview on Friday”) also risked guessing required fields and either failing after confirmation or writing bad data.

## Decision

1. **Layer 0 schema compaction** — shorter descriptions, hoisted enum vocabularies in the system prompt, no `additionalProperties: false`.
2. **Hybrid `ToolRouter` (Option C)** — fuse lexical anchors, optional local embedding similarity (all-MiniLM-L6-v2 via `spring-ai-transformers`), conversation stickiness, and an always-on core set. Cap offered tools at 10. Low confidence widens to core + all read tools; a single router-miss retry uses the full catalog.
3. ~~**Clarification gate** — validate write-tool arguments before confirmation. Missing required slots or `clarifySlots` (e.g. `scheduledAt-time-of-day`) persist a `PendingToolCall` in Redis (`copilot:pending:{userId}:{conversationId}`, 15 min TTL) and return a deterministic Java-built question. Merge partial args on the next turn; max 2 clarification rounds.~~ **Superseded by ADR-017** (`ActionSession` state machine).
4. ~~**`PendingToolCallStore` degrades open** when Redis is unavailable (unlike `ConfirmationStore`, which fails closed).~~ **Superseded by ADR-017** (`ActionSessionStore`).

## Consequences

- Per-turn tool schema tokens stay roughly flat despite catalog growth.
- Embedding adds ~90MB ONNX model and startup cost; disabled in tests via `careerflow.copilot.tools.routing.embedding.enabled=false`.
- No new SSE event in v1 — clarifications are normal assistant messages.
- `delete_resume` remains UI-only; `delete_interview` is included with a descriptive confirmation preview.

## Amendment (2026-08): Clarification reachability and tool-call protocol

Three defects blocked multi-turn scheduling when the model asked for details in prose instead of calling tools:

1. **Relaxed LLM-facing `required` fields** — write tools such as `schedule_interview` expose optional parameters to the LLM via `ToolDefinition.llmRequired`, while `ToolArgumentValidator` and `ClarificationGate` still enforce the full executor schema server-side.
2. **Write replan on pending clarification** — `UserMutationHeuristic.impliesWriteIntent` and an existing `PendingToolCall` trigger a second planning call after read tools resolve IDs.
3. **Tool-call protocol replay** — persisted tool arguments plus a synthetic assistant tool-call message precede each tool result in LLM history so synthesis after read tools does not return empty content.

Blank synthesis now falls back to contextual copy or re-asks pending clarification slots instead of a generic error message. **Amended by ADR-019:** re-plan prose is reused when present; blank synthesis streams retry once non-streaming before fallback.

## Amendment (2026-08): User timezone for interview scheduling

The frontend sends the browser IANA timezone on each chat request. The copilot system prompt anchors date/time in the user's zone and instructs the model to emit `scheduledAt` as local wall-clock `YYYY-MM-DDTHH:mm:ss` without a suffix. `ScheduledAtNormalizer` converts local (or mislabeled `Z`) values to UTC before validation and persistence.

## Alternatives rejected

- Two-phase LLM routing (extra LLM call per turn).
- Fat `action`-discriminated tools (per-action confirmation complexity).
- LLM-generated clarification questions (extra token cost per incomplete request).
