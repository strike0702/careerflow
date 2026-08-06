# ADR-022: Clerk as Identity Provider

**Status:** Accepted  
**Date:** 2026-08

## Context

CareerFlow originally used self-hosted Keycloak ([ADR-001](./ADR-001-use-keycloak-as-identity-provider.md)) with hybrid tunneling for cloud demos ([ADR-021](./ADR-021-deployment-targets-vercel-render-neon-upstash.md)). Keycloak added local infrastructure (container, `keycloak_db`, realm export, tunnel on port 8080) and blocked offline-free portfolio deploys.

We need a hosted IdP that:

- Works on Vercel (React SPA) and Render (Spring resource servers) without tunnels
- Issues standard OIDC JWTs validated locally via JWKS
- Supports self-registration, Google sign-in, and role assignment (`CANDIDATE` / `ADMIN`)
- Preserves ADR-004 ownership via JWT `sub`

Alternatives considered:

| Option | Verdict |
|--------|---------|
| Keep Keycloak + tunnels | Rejected — operational burden, ADR-021 hybrid complexity |
| Auth0 | Viable — deferred for portfolio familiarity with Clerk |
| Dual issuer (Keycloak + Clerk) | Rejected — unnecessary complexity |
| **Clerk (hosted)** | **Accepted** |

## Decision

1. **Replace Keycloak with Clerk** everywhere (local dev, Vercel, Render, k8s demo).
2. **Frontend:** `@clerk/react` v6 with `ClerkProvider` + `AuthProvider` bridge (`clerkAuth.ts`) for non-React token access (axios, SSE, STT).
3. **Backend:** Spring OAuth2 resource server validates Clerk JWTs via `issuer-uri: ${CLERK_ISSUER_URI}`. No Clerk SDK or `CLERK_SECRET_KEY` on resource servers — JWKS validation only.
4. **Roles:** Clerk Dashboard custom session claim `{"metadata": "{{user.public_metadata}}"}`. Backend reads `metadata.role` via shared `ClerkRoleConverter` in `shared-common`. On `user.created`, `user-service` webhook sets `public_metadata.role = "CANDIDATE"` via Clerk Backend API (skips when role already present). Backend also defaults to `CANDIDATE` when claim absent. Set `public_metadata.role = "ADMIN"` in Clerk Dashboard for admin users before first sign-in.
5. **User sync:** `UserService.getOrSyncUser` unchanged in flow — still lazy-creates `User` + `CandidateProfile` on first `/me` call; role source switches from `realm_access.roles` to `metadata.role`.
6. **Remove Keycloak artifacts:** docker-compose service, `realm-export.json`, `keycloak_db`, k8s Keycloak manifests, Keycloak tunnel from hybrid deploy.
7. **Breaking data change:** Clerk `sub` values (`user_xxx`) do not match legacy Keycloak UUIDs. Existing rows orphan; wipe volumes and re-register.

## Consequences

**Positive:**

- No IdP tunnel — simpler hybrid deploy (resume/interview/Kafka tunnels only, per ADR-021)
- Hosted registration, Google, email verification via Clerk Dashboard
- Shared `ClerkRoleConverter` resolves duplicated Keycloak converters ([technical-debt.md](../technical-debt.md))
- `issuer-uri` adds issuer validation (Keycloak config used bare `jwk-set-uri`)

**Negative:**

- Local dev requires internet + Clerk dev instance (no offline auth)
- Clerk free tier limits; production may need paid plan
- Demo users (`candidate@careerflow.com`) gone — create users in Clerk Dashboard
- Bruno API tests no longer use password grant; manual session token copy required
- `azp` (authorized party) claim validation deferred

**Follow-up:**

- Validate `azp` claim against permitted origins in production
- Apply `@PreAuthorize` when admin-only endpoints exist
- Automate Clerk redirect URI for Vercel preview deployments

**Implemented:** `user.created` webhook in `user-service` assigns default `CANDIDATE` role to Clerk `public_metadata`.

**Supersedes:** [ADR-001](./ADR-001-use-keycloak-as-identity-provider.md), [ADR-008](./ADR-008-self-service-registration-and-onboarding.md) (registration/onboarding mechanics; lazy sync and profile banner unchanged).
