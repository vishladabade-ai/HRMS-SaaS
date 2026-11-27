# FRD 03 — Authentication & Access Management

> **Decision 2026-11-28 (ADR 0009):** no Keycloak. identity-service issues tokens with Spring Authorization Server; read "Keycloak" below as "identity-service". The token contract is in ADR 0009.

**Owner:** identity-service + Keycloak · **Build:** Sprint 2 (JWT, gateway), Sprint 3 (users, roles)

## 1. Split of responsibilities
| Keycloak (identity provider) | identity-service (HRMS) |
|---|---|
| Login, logout, password policy, reset, email verification | Tenant ↔ Keycloak organization mapping |
| MFA (TOTP; WebAuthn later), lockout | Users ↔ employees linking |
| SSO: Google, Microsoft (per tenant), SAML/OIDC for enterprise IdPs | Roles, permission matrix, custom roles, user groups |
| Sessions, refresh-token rotation, device list | Data scopes (own/team/department/location/all) |
| Login events | Writes login history to audit-service |

## 2. Functional requirements
| ID | Requirement |
|---|---|
| ACC-001 | Users log in at a single URL; tenant determined by email domain / organization membership or tenant subdomain (open question in FRD 01). |
| ACC-002 | Access token lifetime 15 min; refresh token rotating, 8 h idle / 30 days max (tenant-configurable within limits). |
| ACC-003 | Token claims: `sub`, `tenant_id`, `employee_id` (nullable), `roles`, `perm_version`. Permissions are resolved by services from identity-service (cached), not embedded in full, to keep tokens small. |
| ACC-004 | Password policy per tenant: min length (≥ 10), complexity, history (last 5), expiry (optional). |
| ACC-005 | Lockout after 5 failed attempts for 15 minutes (configurable); admin can unlock. |
| ACC-006 | MFA: tenant can make it optional, required for admins, or required for all. |
| ACC-007 | SSO: tenant admin configures Google Workspace / Microsoft Entra ID; optional "SSO only" mode disables passwords. |
| ACC-008 | User invite: admin creates user (email, name, linked employee optional, roles) → invite email with 72 h link. |
| ACC-009 | Deactivate user: immediate session revocation; automatic on `EmployeeSeparated` at last working day end. |
| ACC-010 | Roles: system role templates (see permission catalog) + custom roles; a role = set of permission + scope pairs. |
| ACC-011 | Permission check API (internal): `POST /internal/authz/check {userId, permission, resourceOwnerEmployeeId?}` → allow/deny, < 5 ms p95 with cache. |
| ACC-012 | User groups: group users for bulk role assignment. |
| ACC-013 | Sessions: user sees active sessions/devices and can revoke; admin can revoke any user's sessions. |
| ACC-014 | IP restrictions (S40): tenant can restrict admin logins to IP ranges. |
| ACC-015 | Every role/permission change is audited with before/after. |

## 3. Events
`identity.user.created.v1`, `identity.user.deactivated.v1`, `identity.role.changed.v1`, `identity.user-roles.changed.v1`, `identity.login.succeeded.v1`, `identity.login.failed.v1`.

## 4. Acceptance (Sprint 3)
- Tenant admin receives invite, sets password, enrols MFA, logs in.
- Custom role "Location HR (Pune)" can view employees only at Pune location.
- Removing a permission takes effect within 60 s without re-login.
