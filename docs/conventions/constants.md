# Constants conventions

CareerFlow uses tiered constant holders — not one mega file. Extract at duplication and contract boundaries only.

## When to extract

| Signal | Action |
|--------|--------|
| Same value in 2+ files or services | Shared or feature constant |
| Cross-stack contract (tool names, headers, event types) | Shared module + document pair |
| Single-use, obvious from context | Leave inline |

## When to keep in place

- Domain **enums** (`ApplicationStatus`, etc.) — canonical source
- `@ConfigurationProperties` — runtime-tunable defaults
- One-off UI limits in a single component

## Backend tiers

| Tier | Location | Examples |
|------|----------|----------|
| Cross-service | `shared-common` | `SecurityConstants`, `HttpConstants`, `CorrelationIdConstants`, `FeignAuthInterceptor` |
| Event contracts | `shared-events` | `EventTypes`, `EventTopics`, `OutboxEventStatus` |
| Service feature | `{service}/shared/constants/` | `CopilotToolNames` |

Pattern:

```java
public final class XxxConstants {
    public static final String FOO = "bar";
    private XxxConstants() {}
}
```

## Frontend tiers

| Tier | Location | Examples |
|------|----------|----------|
| Cross-feature | `src/lib/` | `queryKeys.ts`, `storageKeys.ts`, `constants.ts` (display labels) |
| Feature | `src/features/{feature}/constants.ts` | `COPILOT_TOOL_NAMES` |
| API paths | `features/*/api/*Api.ts` | Co-located unless reused in feature |

## Cross-stack contracts

Keep these in sync manually when changing either side:

| Contract | Backend | Frontend |
|----------|---------|----------|
| Copilot tool names | `CopilotToolNames` | `COPILOT_TOOL_NAMES` in `features/copilot/constants.ts` |
| Application statuses | `ApplicationStatus` enum | `ApplicationStatus` type in `types/application.ts` |
| API prefix | Controllers / gateway | `*Api.ts` paths via gateway |

No OpenAPI codegen yet — grep both sides after renames.
