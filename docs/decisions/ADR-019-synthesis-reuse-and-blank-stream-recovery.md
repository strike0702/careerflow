# ADR-019: Synthesis Reuse and Blank-Stream Recovery

**Status:** Accepted  
**Date:** 2026-08

## Context

After read tools execute, the agent loop re-plans with tools still offered. Groq `openai/gpt-oss-120b` often returns the full user-facing answer on that re-plan call (`toolCalls=[]`, non-blank `content`).

The orchestrator previously discarded that content and issued a fourth LLM call — `streamFinalAnswer` with tools stripped — as the only synthesis path. That call is redundant (~1s latency, extra quota slot) and fragile: harmony-style models can stream zero `delta.content` tokens while still completing successfully. When the stream buffer stayed empty, `AgentOrchestrator` emitted `SynthesisFallbackMessages.AFTER_READ` ("high traffic") even though the provider had already produced the answer on the prior non-streaming call.

This amends the synthesis fallback behaviour in [ADR-014](./ADR-014-application-level-llm-quota-governance.md) and the blank-synthesis note in [ADR-016](./ADR-016-hybrid-tool-routing-and-clarification-gate.md).

## Decision

1. **Carry re-plan content** — `resolveWriteToolCalls` returns a `WritePlan(writeCalls, carriedContent)`. When re-planning after read tools, capture `replanResult.content()` and pass it to `streamFinalResponse` as `initialContent` when no write outcome short-circuits the turn.
2. **Chunked token emission** — non-streamed synthesis (reused or recovered) is emitted via `SynthesisChunker` (~48-char whitespace-boundary chunks) as SSE `token` events so the frontend typewriter effect is preserved.
3. **Blank-stream recovery** — if `streamFinalAnswer` completes with an empty buffer, retry once with non-streaming `complete()` (no tools). On success, emit chunked tokens; on operational failure or still-blank content, fall through to `SynthesisFallbackMessages`.
4. **Observability** — counters `copilot.synthesis.source` (`reused|streamed|recovered|fallback`), `copilot.synthesis.blank_stream`; stream logs include `chunks`, `emptyChunks`, `finishReason`.

## Consequences

**Positive:**

- Read-only turns after tool execution use two LLM calls instead of three.
- Groq gpt-oss blank-stream regressions recover without misleading "high traffic" copy in the common case.
- Quota slots saved on every reused turn.

**Negative / deferred:**

- Groq `reasoning` channel mapping in Spring AI streaming is not addressed here; recovery handles the symptom. Revisit if blank streams persist after reuse.

## Alternatives rejected

- Passing tool schemas into the synthesis stream — models emit tool-call deltas with no prose.
- Dropping SSE streaming for all synthesis — worse UX on providers that stream reliably.
