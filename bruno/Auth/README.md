# Bruno Auth

Clerk does not expose a password-grant token endpoint for API testing.

## Get a session token

1. Sign in to the CareerFlow app in your browser (local or deployed).
2. Open DevTools → Application → Cookies (or Network tab on an API call).
3. Copy the Clerk session JWT from the `Authorization: Bearer` header on any `/api/v1/*` request.
4. In Bruno, set the collection variable `authToken` to that value (without the `Bearer ` prefix).

All requests use `auth: inherit` and pick up the bearer token from the collection.

## Admin role testing

In the Clerk Dashboard, set the user's `public_metadata` to `{"role": "ADMIN"}` and sign in again to get a token with the admin role claim.
