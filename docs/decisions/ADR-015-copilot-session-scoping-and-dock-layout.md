# ADR-015: Copilot Session Scoping and Dock Layout

**Status:** Accepted  
**Date:** 2026-08

## Context

The Copilot dock persisted the active conversation id in `localStorage` without expiry or user scoping. Users returning after days saw stale chat history. The dock also used a fixed 380px width with a narrow collapse rail that did not reclaim dashboard space.

Requirements:

1. Each new Copilot **session** should start with a clean chat (fresh login, new tab, or idle timeout).
2. Historical conversations must remain in PostgreSQL and be reachable from the full `/copilot` page.
3. The dock should be horizontally resizable, fully closable, and keyboard-accessible.

## Decision

### Active session vs persisted history

Separate two concepts:

| Concept | Storage | Lifetime |
|---------|---------|----------|
| **Persisted conversation** | PostgreSQL (`conversations`, `messages`) | Until user deletes via `/copilot` |
| **Active session pointer** | Browser `sessionStorage` key `copilot.session:{jwt.sub}` | Tab lifetime + 60-minute idle TTL |

The session entry holds `{ conversationId, lastActivityAt }`. On read, if `now - lastActivityAt > 60 minutes`, the entry is cleared and the dock opens empty. Activity (send, stream, confirm) refreshes `lastActivityAt`. Tab reload within TTL rehydrates from the server; new tab / browser restart / long idle opens clean.

Legacy `localStorage['copilot-active-conversation-id']` is removed on first load. No backend schema or API changes.

### Dock layout preferences

| Preference | Storage | Default |
|------------|---------|---------|
| Open/closed | `localStorage['copilot-dock-open']` | Open |
| Panel width | `localStorage['copilot-dock-width']` | 380px |

Width clamps: min 320px, max `min(640, viewport - 256 nav - 480 main)`. Resize uses pointer capture on a left-edge separator (no new dependency). Close animates width to 0; panel stays mounted with `inert` so in-flight streams survive reopen.

Desktop reopen: header Bot toggle or `Cmd/Ctrl + /`. Below `lg`, existing Sheet + FAB unchanged.

### Route guard

`CopilotDock` returns `null` on `/copilot` **before** mounting session hooks, so dock and full-page Copilot do not share stale React state.

## Consequences

- Users get fresh chat per tab session without losing history.
- Session pointer is scoped by JWT `sub` (no cross-user leak on shared browser).
- Dock width/open prefs survive browser restarts; active chat does not.
- No copilot-service deployment required.
- Future server-side session TTL or archive flags can layer on without changing this client model.

## Alternatives Considered

- **Server session / TTL on conversations** — rejected for v1; adds schema and lifecycle complexity when client scoping suffices.
- **`react-resizable-panels`** — rejected; conflicts with mobile Sheet and overlay nav for a single drag edge.
- **Keep 48px collapse rail** — rejected; user requested full close with dashboard expansion.
