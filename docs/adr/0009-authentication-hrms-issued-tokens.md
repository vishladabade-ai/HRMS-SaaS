# ADR 0009 — Authentication: HRMS-issued JWT access tokens (no Keycloak)

**Status:** Accepted · **Date:** 2026-11-28

## Context
The plan assumed Keycloak for login, SSO and MFA. Keycloak needs Docker/extra infrastructure, which
the team does not want to run now. Decision 2026-11-28: **HRMS issues its own tokens.**

## Decision
1. **Issuer:** identity-service (Sprint 3), built on **Spring Authorization Server**: login, users,
   roles, permission resolution, MFA, later Google/Microsoft SSO. Publishes its signing keys at a
   JWKS endpoint; signs RS256 access tokens (15 min) with rotating refresh tokens.
2. **Access token claims** (contract between identity-service and every service):

   | Claim | Meaning |
   |---|---|
   | `sub` | user id (UUID) |
   | `iss` | issuer; must match `hrms.security.jwt.issuer` |
   | `exp`, `iat`, `jti` | standard |
   | `user_type` | `TENANT` or `PLATFORM` |
   | `tenant_id` | required for TENANT users, forbidden for PLATFORM users |
   | `employee_id` | optional link to the employee record |
   | `name` | display name |
   | `roles` | role codes |
   | `perms` | permission codes (docs/architecture/permission-catalog.md) |

3. **Gateway** validates every `/api/**` token (except `public-paths`), strips client-sent
   `X-Tenant-Id`/`X-User-Id` and sets them from the token, and forwards the token.
4. **Every service re-validates the token** (`common-security`, zero trust): 401 for missing/invalid
   tokens, 403 `TENANT_MISMATCH` / `IDENTITY_MISMATCH` when headers and token disagree, 403
   `PERMISSION_DENIED` from `@RequiresPermission`. Audit and event actor = token subject.
5. **`platform.*` permissions only count for PLATFORM users**, so a mis-issued tenant token can never
   reach platform APIs.
6. **Key source:** shared environments use `jwks-uri` (identity-service). Local development, until
   identity-service exists, uses `tools/dev-token/DevToken.java`: it creates an RSA key pair in the
   git-ignored `.tools/dev-keys/` and signs tokens; services read the public PEM.

## Consequences
- ✅ No extra infrastructure; the whole login path can be built and tested on a developer machine.
- ✅ The token contract is fixed now, so services built before identity-service already enforce it.
- ⚠️ We own login security (password storage, MFA, lockout, SSO), so identity-service needs careful
  review and a penetration test before release.
- ⚠️ Dev keys and DevToken are for local machines only; shared environments must set `jwks-uri`.
