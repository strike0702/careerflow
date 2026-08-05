# ADR-018: Copilot Temporal Slot Model

**Status:** Accepted  
**Date:** 2026-08

## Context

Interview scheduling failed when users gave date and time across turns (for example “schedule Groww on Friday”, then “5pm”). Root cause: a single `scheduledAt` argument held ambiguous state — partial knowledge encoded as midnight sentinels, local wall clock mixed with UTC instants, and conversion at both `WriteActionCoordinator` and `ToolExecutor`. Clarification skipped the time question after an early UTC shift; confirm double-converted and landed on the wrong day.

ADR-017’s ActionSession model fixed multi-turn state ownership but still relied on the `scheduledAt-time-of-day` clarify-slot string and `SlotClarificationChecker` midnight heuristic.

## Decision

1. **Split temporal slots** — composite tool args (`scheduledAt`, `joiningDate`, `applicationDate`) decompose on ingress into first-class local slots (`scheduledDate` + `scheduledTime` for datetimes; date-only for others). Agent state is always local wall clock, never UTC.
2. **`agent.temporal` package** — `TemporalSlotCodec` is the only local↔UTC boundary. `TemporalArgumentDecomposer` runs in `WriteActionCoordinator`; `TemporalArgumentComposer` exposes `composeForExecution` (UTC `Instant` string) and `composeForDisplay` (local wall clock for SSE).
3. **Single conversion point** — `ToolExecutor.execute` composes temporal args once before schema validation and Feign dispatch. No other layer may normalize or convert temporal values.
4. **ClarificationGate** — validates a composed execution preview against `parametersSchema`; reports `scheduledDate` and `scheduledTime` as independent missing slots with catalog questions. Genuine `00:00` is a known value, not “unknown”.
5. **Catalog-driven extractors** — `RelativeDateSlotExtractor` and `TimeOfDaySlotExtractor` target `SlotCatalog` DATE/TIME specs; require explicit temporal cues (no bare integers). Record `_scheduledDateCue` provenance for `TemporalSanityGuard` roll-forward.
6. **Redis key bump** — `copilot:action-session:v3:{userId}:{conversationId}` (session payload holds split slots instead of composite UTC).

## Consequences

- Frozen outward contracts: interview HTTP DTOs (`scheduledAt` as `Instant`), LLM tool schemas, SSE event names, frontend `confirmation_required.arguments.scheduledAt`.
- Removed: `ScheduledAtNormalizer`, `SlotClarificationChecker`, `ToolDefinition.clarifySlots`, `scheduledAt-time-of-day`, sentinel-based “unknown time” detection.
- ADR-017 ActionSession decisions remain; its clarification-slot detail (`scheduledAt-time-of-day`) is superseded by this ADR.
- New copilot invariants I6 and I7 in `.cursor/rules/copilot-agent.mdc`.

## Alternatives rejected

- Patch double conversion with smarter `Z`-suffix detection — treats symptom, not ambiguous state.
- Keep midnight sentinel for “time unknown” — breaks under timezone shifts and blocks real midnight scheduling.
- LLM-authored date/time clarification — violates I2 and loses session continuity.
