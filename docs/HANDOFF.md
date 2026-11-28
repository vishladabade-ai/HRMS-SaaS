# HRMS SaaS — Project Handoff for a New Claude Session

> **Purpose.** This file contains everything an AI assistant needs to continue this project: what has been built, the decisions made, the user's working rules, the local setup, and the next steps.
> **State as of:** 2026-11-28. Last commit: `09b44cc`. Local branch `main` is **14 commits ahead of `origin/main`**, and the user pushes these commits themselves.
> **For the user:** upload this file to the new Claude account, and also give it access to the repository folder `d:\hrms-new-management-system`, which contains the code, ADRs, FRDs and sprint plan. Paste the starter prompt in §17 as your first message.
>
> **Contents.** Part A (§1–§17) covers project context, decisions, state and next steps. **Part B (§18–§25) is the developer guide:** what to install, which stack each part uses, coding guidelines for backend services and the frontend, testing, and the definition of done.

---

## 1. What the project is

A **multi-tenant HRMS (Human Resource Management System) delivered as SaaS**. The full blueprint has **40 modules**: platform, organisation, auth/access, core HR, attendance, leave, shifts, payroll (India), recruitment, onboarding, performance, learning, benefits, expenses, assets, helpdesk, compliance, analytics, integrations, billing and more.

- **Repository:** `https://github.com/vishladabade-ai/HRMS-SaaS.git`. The local path is `d:\hrms-new-management-system`, on Windows 11.
- **Delivery plan:** 40 two-week sprints (80 weeks) in `docs/sprint-plan.md`, grouped into phases 0–9 with 7 releases.
- **Current position:** Sprint 1 and Sprint 2 are done (S2-09 and S2-10 deferred). **Sprint 3 is in progress**; §9 lists what remains.
- **Two kinds of users:**
  - **Platform users** (the HRMS operator / Product Owner) manage tenants and plans.
  - **Tenant users** (each customer organisation's admins and employees) use the HR modules.

---

## 2. User's working rules and preferences (follow these strictly)

The user decided each of these explicitly. Do not re-open them unless the user does.

| # | Rule | Notes |
|---|---|---|
| 1 | **Maven only, never Gradle** | The user said "remove gradle", "i want maven". Use the wrapper `backend/mvnw` (Maven 3.9.11). |
| 2 | **MySQL, with each service owning its own database** | Database `hrms_<service>`, user `<service>_svc` with password `hrms_local` locally. |
| 3 | **No Kafka** | Events use a **transactional outbox in MySQL**. Between services, events travel by **signed HTTP push** (ADR 0003). A broker can replace HTTP later. |
| 4 | **No Keycloak** | HRMS issues its own tokens from **identity-service on Spring Authorization Server** (ADR 0009, "option 1"). |
| 5 | **The user pushes to git themselves** | Commit locally when asked or at the natural end of a work item, but **never push**. |
| 6 | **Never commit `coding strands.md`** | It is the user's coding-standards document and they edit it themselves. It always shows as modified (`M`) in `git status`. Leave it alone. Stage with `git add <paths>` or `git add -A -- . ':!coding strands.md'`. |
| 7 | **Never commit `.tools/`, `.env` or `*.pem`** | Local tools, secrets and dev keys live in the git-ignored `.tools/`. |
| 8 | **Keep existing code and response formats** | Do not refactor existing code or change existing API responses to match "coding strands.md". Use the standards only for **new** work ("keep your existing response"; "if you want something take it from coding strands.md, otherwise what you created don't change"). Bug fixes and requested redesigns are fine. |
| 9 | **UI = Ant Design 6** | The user chose this on 2026-11-28 over shadcn/ui. The user expects a **production-level UI, not a simple one**. Their exact words about the first hand-made UI: "ui not good and pagination also not good". |
| 10 | **Test every function yourself** | Before calling UI work done, run every function in a real browser (headless Edge, see §12) and review screenshots, in addition to the unit tests. |
| 11 | **Communication style** | The user writes short messages in informal English with typos ("next stape", "alwase"). Reply clearly and concisely. Recommend one option rather than listing many, and ask only when a choice is genuinely theirs. Phrases like "Yes", "start", "continue" and "option 1" mean: proceed with the recommendation just given. |
| 12 | **Privacy** | Do not put the user's personal details in requests to external services. |

The coding-standards file "coding strands.md" (repo root) covers, among other things:
- centralised exceptions and error codes;
- logging rules (never log passwords or tokens);
- server-side pagination;
- tenant isolation;
- security (bcrypt/Argon2, MFA, lockout, expiring reset links);
- frontend standards §12: one API client, loading/empty/error states, form rules, tables with server-side pagination, sort and filter, and lazy loading;
- the testing stack, which names **Playwright** for end-to-end tests.

---

## 3. Technology stack (versions in use)

**Backend**
- Java **21**, Spring Boot **3.5.6**, Spring Cloud **2025.0.0**, Maven multi-module build in `backend/`.
- MySQL **8.4.11**, Flyway **11.20.3**, Hibernate 6 with `ddl-auto: validate`.
- Spring Authorization Server **1.5.2** in identity-service.
- Spring Cloud Gateway (WebFlux) as the gateway.
- Checkstyle and Spotless (formatting), ArchUnit (architecture rules), JaCoCo (coverage).
- Testcontainers, or a real local MySQL selected through `HRMS_TEST_DB_URL`.

**Frontend** (`frontend/`)
- React **18.3.1**, TypeScript **5.8.3**, Vite **6.3.5**, Node **22**.
- react-router-dom **6.30.1**, with the v7 future flags switched on in `src/app/routerFuture.ts`.
- **antd 6.7.0**, **@ant-design/icons 6.3.4**, and dayjs (pulled in by antd).
- Vitest, Testing Library (React and jest-dom), ESLint 9, Prettier.

**Local tooling** (portable, in the git-ignored `.tools/`)
- JDK 21: `.tools/jdk/jdk-21.0.13.1+2`
- Node 22.23.5: `.tools/node/node-v22.23.5-win-x64`
- MySQL 8.4.11: `.tools/mysql/mysql-8.4.11-winx64`, with config `.tools/mysql/my.ini` and data in `.tools/mysql-data`
- Dev JWT keys: `.tools/dev-keys/jwt-private.pem` and `jwt-public.pem`
- `.tools/login.sh`: a curl helper that runs the PKCE login and prints an access token

**Infrastructure later:** Redis for the gateway rate limiter in production (memory locally), and SeaweedFS for S3-compatible storage (MinIO's image is gone).

Docker isn't used on this machine. `deploy/local/docker-compose.yml` exists, but parts of it predate the no-Kafka decision.

---

## 4. Architecture

### 4.1 Services and ports (local)

| Service | Port | Database | Role |
|---|---|---|---|
| gateway | 8080 | none | Single entry point for `/api/**`. Validates JWTs, sets identity headers from the token, CORS, security headers, per-user rate limit, standard error envelope. **Never routes `/internal/**`.** |
| hello-service | 8081 | `hrms_hello` | Sprint 1 sample service; used by the "System status" page. |
| platform-service | 8082 | `hrms_platform` | Tenants, plans, module catalog, subscriptions and entitlements (FRD 01). |
| identity-service | 8083 | `hrms_identity` | Login server (OAuth 2.1 / OIDC), accounts, roles, invitations, tenant status copy (FRD 03). |
| MySQL | 3306 | | root password `root_local` locally. |
| Vite dev server | 5173 | | The React app. It proxies `/api` to the gateway. |

### 4.2 Shared libraries (`backend/platform-libs/`)

- **common-web**
  - **Responses (ADR 0004).** Success is `ApiResponse<T>`: `{data, meta{page,size,totalElements,totalPages}, traceId}`. Errors are `{error{code,message,details[{field,code,message}]}, traceId}`. `GlobalExceptionHandler`, `ErrorCodes`, and `Exceptions.*` (BadRequest 400, PermissionDenied 403, NotFound 404, Conflict 409, BusinessRule 422).
  - **Paging.** The `PageQuery` parser reads `page` (0-based), `size` (default 20, max 200), `sort=field,asc|desc`, `filter=field:op:value` (ops: eq, ne, gt, gte, lt, lte, like, in, between, null) and `q` for search. Allowed fields are declared per endpoint with `@QuerySpec`.
  - Also `Money` (decimal as a string plus currency) and `UuidV7`.
- **common-tenant**
  - Shared schema with a `tenant_id` column, Hibernate `@TenantId` and a `TenantContext`.
  - **`TenantStatementInspector` guard:** it rejects unscoped SELECT/INSERT on tenant tables and rewrites UPDATE/DELETE to add `AND tenant_id = X'..'`.
  - `@TenantSafeNativeQuery(reason=…)` marks reviewed exceptions.
- **common-audit**: `AuditedEntity` and `TenantAuditedEntity` (UUIDv7 id assigned on construction, audit columns, `version`, soft delete) and `@Sensitive`. Every change becomes an `audit.entity.changed.v1` event in the same transaction.
- **common-events**: transactional **outbox** (`outbox_event`, `processed_event`) plus **HTTP push** (§4.4).
  - `EventPublisher.publish(type, subject, data[, tenantId])` must be called inside a transaction.
  - The dispatcher claims events with `SELECT … FOR UPDATE SKIP LOCKED` and a lease. Each `EventHandler` runs in its own transaction **as the event's tenant**, exactly once per handler.
  - Retries use backoff from 5 s doubling to 1 h. After 10 attempts an event is `DEAD`. Delivered events are purged after 30 days.
  - The event type format is `<service>.<aggregate>.<event>.v<n>`.
- **common-security**: a JWT resource server that builds `HrmsPrincipal` (userId, type PLATFORM/TENANT, tenantId, employeeId, name, roles, permissions).
  - `@RequiresPermission({...})` means **any of** the listed permissions.
  - `platform.*` permissions only count for PLATFORM users.
  - `IdentityConsistencyFilter`, and `hrms.security.public-paths`. The API filter chain runs at `@Order(LOWEST_PRECEDENCE-100)`.
- **common-test**:
  - `@HrmsIntegrationTest(properties = {"hrms.test.database=…"})` uses real MySQL through `HRMS_TEST_DB_URL`, otherwise Testcontainers.
  - `TestJwt` for test tokens with issuer `hrms-test`.
  - ArchUnit rules: `HrmsArchitectureRules` and `HrmsTenantArchitectureRules`.
  - **Layers:** packages `api` → `application` → `domain`. `api` may only use `application`. `infrastructure` is used only by Spring. **Do not put domain imports in `api` classes.**

### 4.3 Authentication (ADR 0009)

- identity-service issues RS256 JWTs. Locally it uses the DevToken keys, so the gateway and services already trust it. The issuer is `http://localhost:8083`.
- **Access token claims:** `sub` (user id), `user_type`, `tenant_id`, `employee_id`, `name`, `roles`, `perms`. Tokens last **15 minutes**. The ID token carries `name` and `email`.
- **Web client:** public client `hrms-web` using authorization code + **PKCE (S256)**.
  - Redirect URI `http://localhost:5173/auth/callback`; post-logout URI `http://localhost:5173/`; allowed origin `http://localhost:5173`.
  - There are no refresh tokens for public clients. The SPA keeps tokens **in memory only**. After a page reload it signs in again silently using the identity-service session.
- **Login form:** Spring Security's default page for now (a branded page is still to do). Email is the username. The authenticated principal name is the user id. After 5 wrong passwords the account locks for 15 minutes. Wrong password and unknown email look the same.
- **Bootstrap accounts** (local dev defaults, in `application.yml`):
  - Platform owner `owner@hrms.local` / `Owner@12345` (role PRODUCT_OWNER).
  - Demo tenant admin `admin@acme.local` / `Admin@12345`, tenant `0193f2c4-0000-7000-8000-00000000000a` (roles ORG_ADMIN, SUPER_HR_ADMIN).
- **Logout:** OIDC RP-initiated, `GET /connect/logout?client_id=hrms-web&id_token_hint=…&post_logout_redirect_uri=http://localhost:5173/`.
- `GET /api/v1/identity/me` returns the signed-in user's current profile, roles and permissions.

### 4.4 Events between services: HTTP push (ADR 0003 §5)

**Sender side**
- Configured under `hrms.events.http.subscriptions[]` with `name`, `url`, `event-types` (exact or `prefix*`) and `secret`.
- Each subscription becomes an outbox handler named `http:<name>`, so it gets retries, DEAD handling and exactly-once delivery per subscriber.
- Only the service's **own** events are forwarded, so there are no loops.

**Wire format**
- `POST /internal/events`; the body is the envelope JSON.
- Headers: `X-HRMS-Source`, `X-HRMS-Timestamp`, and `X-HRMS-Signature: sha256=HMAC(secret, ts + "." + body)`.
- Requests older than 5 minutes are rejected. Secrets must be at least 16 characters.

**Receiver side** (`hrms.events.http.receiver.enabled=true`, with one `secrets.<source>` per sender)
- Verifies the signature and stores the event in its own outbox **under the same event id**. A duplicate delivery is acknowledged and stored once.
- Responds 202 with `{eventId, duplicate}`.
- Local handlers then process the event.

**Currently wired:** platform-service pushes `platform.tenant.*` to identity-service.
- URL: `${IDENTITY_EVENTS_URL:http://localhost:8083/internal/events}`
- Secret: `local-dev-platform-events-secret`, configurable by env (`PLATFORM_EVENTS_SECRET` on the receiver, `IDENTITY_EVENTS_SECRET` on the sender).

**Backfill / new subscriber:** set old events back to `PENDING`. Only handlers that haven't processed them yet will run.

**Spring Boot gotcha:** list binding does **not** merge entries across property sources. Define whole list entries in one source.

---

## 5. platform-service (FRD 01) — what exists

**Migrations**
- V1–V3: catalog, outbox and related tables.
- V4: `plans_tenants_subscriptions`.
- V5: seed plans.

**Seeded plans**

| Plan | Price | Notes |
|---|---|---|
| TRIAL ("Free trial") | ₹0 flat / month | 14 days; 50 employees; 11 modules |
| STARTER | ₹60 per employee / month | 200 employees; 250 users; 20 GB; 12 modules |
| GROWTH | ₹120 per employee / month | 1,500 employees; 15 modules |
| ENTERPRISE | ₹200 per employee / year | unlimited; 17 modules |

**Tenant statuses and allowed changes:** `TRIAL → ACTIVE → GRACE → READ_ONLY → SUSPENDED → CLOSED`.
- TRIAL → ACTIVE or SUSPENDED
- ACTIVE → GRACE or SUSPENDED
- GRACE → ACTIVE, READ_ONLY or SUSPENDED
- READ_ONLY → ACTIVE or SUSPENDED
- SUSPENDED → TRIAL, ACTIVE or CLOSED
- Reactivating returns the tenant to TRIAL if its trial is still running, otherwise ACTIVE.

**Tenant API** (`/api/v1/platform/tenants`)

| Method and path | Permission | What it does |
|---|---|---|
| `GET /` | `platform.tenant.view` | List. Sortable: name, code, createdAt, status. Filterable: status, signupSource, country. `q` searches name and code. |
| `POST /` | `platform.tenant.create` | Register a tenant (body below). |
| `GET /{id}` | `platform.tenant.view` | Tenant detail, including `version`. |
| `PATCH /{id}` | `platform.tenant.update` | Body `{version, name, legalName}`. A stale version returns 409 `VERSION_CONFLICT`. |
| `POST /{id}/actions/suspend` and `/actions/reactivate` | `platform.tenant.suspend` | Body `{reason}`, 5–500 characters. |
| `GET /{id}/status-history` | `platform.tenant.view` | Status changes. |
| `GET /{id}/entitlements` | `platform.tenant.view` | Modules, limits, `loginAllowed`, `writesAllowed`. |

Register body: `{code, name, legalName?, country (default IN), planCode, primaryAdmin{email,name}, companyDomain?}`.

Errors the screens depend on:
- `TENANT_CODE_TAKEN` (409), `TENANT_CODE_RESERVED` (422), `PLAN_NOT_AVAILABLE` (422).
- `VALIDATION_FAILED` (400), with field paths such as `primaryAdmin.email`.

**Plan API** (`/api/v1/platform/plans`)
- `GET` and `GET /{id}`: any of `platform.plan.configure`, `platform.tenant.create` or `platform.tenant.view`.
- `POST`: create a DRAFT, requires `platform.plan.configure`.
- `POST /{id}/actions/publish`: publishes and retires the previous version.

**Also:** a module catalog (`/api/v1/platform/modules`), and events `platform.tenant.created.v1` and `platform.tenant.status-changed.v1`, which are pushed to identity-service.

**Platform permissions** (PRODUCT_OWNER has the 11 listed under "Roles"):
- Tenants: `platform.tenant.view|create|update|suspend`
- Plans and subscriptions: `platform.plan.configure`, `platform.subscription.view|update`
- Other: `platform.config.configure`, `platform.audit.view`, `platform.support.access`, `platform.announcement.create`

---

## 6. identity-service (FRD 03) — what exists

**Migrations**
- V1: `user_account`, `role`, `role_permission` and `user_account_role`. `user_account` is **not** tenant-scoped, because login looks users up by email across tenants. Email is unique platform-wide.
- V2: OAuth2 authorization tables (JDBC authorization service).
- V3: outbox.
- V4: `tenant_state`.
- V5: `user_invitation`.

**Tenant sync** (`PlatformTenantEventsHandler`, named `identity-tenant-sync`)
- On `tenant.created`, identity-service:
  - records the tenant's status;
  - creates the default roles ORG_ADMIN, SUPER_HR_ADMIN and EMPLOYEE (from `RoleTemplates`);
  - creates an **INVITED** primary admin with ORG_ADMIN and SUPER_HR_ADMIN;
  - **issues an invitation**.
- The handler is idempotent. An email already used by another account is never attached to the new tenant.
- On `status-changed`, it updates `tenant_state`. **SUSPENDED and CLOSED tenants' users cannot log in.** A tenant with no recorded state is still allowed.

**Invitations** (added this session)
- **Token:** 256-bit random, stored only as SHA-256. It expires after **72 hours**, a new invitation revokes older unused ones, and each link works once.
- **Delivery:** `InvitationSender` runs **after commit**. Locally, `hrms.identity.invitations.log-links=true` (env `INVITE_LOG_LINKS`) writes the link to the log as `DEV ONLY - invitation for … : http://localhost:8083/invite?token=…`. Shared environments must keep this **false**, because the link is a credential; there is no email until the notification service exists (Sprint 5).
- **Set-password page** `/invite`:
  - Server-rendered with Thymeleaf on identity-service, so the token and the new password never pass through the SPA or the gateway.
  - CSRF-protected, with `Referrer-Policy: no-referrer` and no-store.
  - Unknown, expired, used and replaced links all return the same **410** page.
- **Password policy** (`PasswordPolicy`): at least 10 characters with a letter and a digit, not the name or email, not a common password, and at most 72 bytes (bcrypt's limit).
- **After setting the password:**
  - identity-service starts its session the way the login form would: a new session id, and a principal that carries no password hash (the authorization server stores the principal);
  - it redirects to `http://localhost:5173/?welcome=1`;
  - the SPA then signs in silently and shows "Your account is ready".
- **Resend API:** `POST /api/v1/identity/invitations {email}` returns 202 `{userId, email, expiresAt}`.
  - Platform users need `platform.tenant.update` and can resend for any tenant.
  - Tenant users need `access.user.create` and can resend only inside their own tenant; otherwise they get 404 `USER_NOT_FOUND`.
  - An already-active user returns 409 `USER_NOT_INVITED`.
- **Events:** `identity.user.invited.v1` and `identity.user.activated.v1`.

**Bug fixed this session:** the `roles` and `perms` claims were JDK immutable lists. Spring Security's Jackson allowlist rejected them when reading a stored authorization back, so `/connect/logout` failed. They now use `ArrayList`.

---

## 7. Frontend — what exists (`frontend/src/`)

```
app/            App.tsx (router, lazy routes, permission guards), Providers.tsx (antd ConfigProvider+App, Auth, Toast),
                theme.ts (brand tokens, light/dark from OS, motion off under test), routerFuture.ts, global.css
app/shell/      AppShell.tsx (collapsible Sider + icons + sections, phone Drawer, header with account menu,
                session-expired banner), navigation.ts (NAV_ITEMS with permission/userType rules, activeNavItem)
shared/auth/    pkce.ts, oidc.ts (startLogin, completeLogin [state check, dedup], logout, safeReturnTo),
                session.ts (in-memory tokens, claims → HrmsUser), AuthProvider.tsx, useAuth.ts,
                RequireAuth.tsx (silent sign-in on reload or ?welcome=1), RequirePermission.tsx (403 page)
shared/api/     client.ts (single API client: bearer, 15 s timeout, cancellation, shared in-flight GETs,
                ApiError kinds unauthorized/forbidden/notFound/validation/badRequest/conflict/rateLimited/server/
                network/timeout/cancelled, 401 → "session expired"), useApiQuery.ts
shared/ui/      PageHeader, StatusBadge (Tag + icon), states.tsx (ErrorState via Result with trace id + retry,
                EmptyState), FullPageMessage, BrandMark, ToastProvider/toast.ts (antd message), format.ts
                (dates, money, limits, humanize, moduleLabel), formErrors.ts
shared/hooks/   useDebouncedValue, useUnsavedChangesWarning (router blocker + beforeunload)
pages/          SignInPage (brand panel + card), AuthCallbackPage, HomePage (platform dashboard: tenant counts
                by status, quick actions, account card; welcome alert), NotFoundPage, SystemStatusPage
features/platform/  api.ts (types + platformApi + byTier + PERMS), TenantsPage (antd Table, server-side paging
                with numbered pages, 10/20/50/100, jump-to-page, "x–y of N", sort, status filter, debounced
                search, refresh, row click, URL state via tenantListQuery.ts — 1-based page in URL),
                RegisterTenantPage (sectioned Form, plan picker cards, rules from registerTenantForm.ts, server
                field errors, unsaved warning computed from live values, noValidate), TenantDetailPage
                (Descriptions, Statistics, module Tags, status Timeline), TenantActions (Edit / Suspend /
                Reactivate modals), ResendInvitationButton (Popconfirm), PlansPage (cards by tier, retired toggle,
                publish with Popconfirm), fixtures.ts
features/system-status/  ServiceStatus (Sprint 1 component, restyled)
test/           setup.ts (matchMedia, ResizeObserver, fast getComputedStyle, asyncUtilTimeout 8 s), render.tsx
                (renderRoutes/renderPage with Providers + memory data router, mockApi/ok/fail), screen.ts
                (desktopScreen/phoneScreen), tokens.ts (fake JWTs, signIn helper)
```

**Routes:** `/` (Home), `/auth/callback`, `/system-status`, `/platform/tenants`, `/platform/tenants/new`, `/platform/tenants/:id`, `/platform/plans`, and `*` (404).

**Menu visibility:** platform pages appear only for PLATFORM users who hold the matching permission. Organisation users currently see only Home.

**Build:** the initial JavaScript is about 275 kB gzipped, mostly antd core. Table and form pages are lazy-loaded chunks.

---

## 8. Commit history (main)

```
09b44cc Frontend: production UI on Ant Design 6, tested end to end in a browser
6558d2b Sprint 3: invitations - invited users set a password and are signed in
0437741 Sprint 3: platform screens for tenants and plans
009435d Sprint 3: frontend login (OIDC + PKCE) and app shell; fix identity logout
251ebf0 Sprint 3: HTTP push of events between services; identity reacts to tenants
fd5a4a0 Sprint 3: tenant management in platform-service (FRD 01 §3.1-3.2)
27d5620 Sprint 3: identity-service login server (Spring Authorization Server)
46a10e0 Sprint 2: common-security and gateway token checks (S2-03, option 1)
10b94dd Sprint 2: common-events outbox and in-service delivery (S2-05)
c5e6cbb Sprint 2: API gateway (S2-07)
17b4195 Sprint 2: platform-service with module catalog (S2-08)
3df83d5 Sprint 2: common-test shared test kit (S2-06)
a39f048 Sprint 2: common-audit library (S2-04)
520dde7 Sprint 2: common-web and common-tenant shared libraries
8da0dc9 Switch to MySQL (database per service) and run stack locally
88da7af Sprint 1: foundation
```

Commit messages end with a `Co-Authored-By: Claude …` line. Origin is 14 commits behind; the user will push.

---

## 9. Where we are and what's next

### Sprint 3 goal: "Product Owner can create tenants; each tenant admin can log in"

**Done**
- Tenants and plans (backend, and UI on Ant Design)
- Login with PKCE, logout and silent re-login
- Tenant status sync to identity-service over HTTP push
- Suspended tenants are blocked from logging in
- Invitation → set password → signed in
- Platform dashboard counts

**Remaining**, in the recommended order:

| # | Item | Sprint 3 acceptance criterion |
|---|---|---|
| **2 (NEXT)** | **Users and roles** for tenant admins: Users page (list, invite, deactivate, resend invite), Roles page (custom roles from the permission catalog `docs/architecture/permission-catalog.md`, assign to users), backend APIs in identity-service | "Custom role with limited permissions works end-to-end" |
| 3 | **Module entitlement check**: a module not in the plan is hidden from the menu, and the gateway returns 403 `MODULE_NOT_ENTITLED` (entitlements cached, invalidated by `EntitlementsChanged`) | "Module not in plan → hidden in menu and API 403" |
| 4 | **audit-service**: store `audit.entity.changed.v1` events (append-only, partitioned by month), search API and screen | "Audit shows who created each tenant/role" |
| 5 | **MFA (TOTP)** and the rest of the password policy in identity-service; branded Thymeleaf login page | "… enables MFA" |
| 6 | **config-service**: tenant settings, number sequences (`EMP-{YYYY}-{seq}`), timezone, currency, date format, language | Groundwork for Sprint 4 |
| 7 | Module catalog screen, plan create/edit UI, the end-to-end QA flow (create tenant → admin login → create role → assign), i18n | Demo |

The user was asked at the end: *"Next: users and roles (#2) … Shall I start, or move the browser tests into Playwright first?"* They haven't answered yet; that question is open.

### Other open items

- **Move the browser end-to-end checks into the repo as a Playwright suite.** The standards name Playwright. Today's 60-check browser test exists only as temporary scripts (§12).
- **S2-09 observability** (OpenTelemetry, Prometheus, Grafana, Loki, Tempo, Sentry) was deferred because it needs Docker.
- **S2-10 Spring Boot 4 spike** was deferred.
- **Branded login page:** the identity-service login is still Spring's default page.
- **Token refresh:** none yet. After 15 minutes a "session expired" banner offers to sign in again.
- **Suspending a tenant doesn't revoke tokens already issued.** They stay valid until they expire (at most 15 minutes).
- **No email delivery yet.** Invitations are logged locally (Sprint 5 notification service).
- `deploy/local/docker-compose.yml` and parts of `README.md` and `docs/sprint-plan.md` still mention Kafka and Keycloak from before the decisions in §2. **The decisions in §2 win.** Update those documents when convenient.

### After Sprint 3

Sprint 4 is the organization-service: legal entities, branches, locations, a department tree with closure table, positions with effective dating, and an org chart `?asOf=`. Then Sprint 5, Core HR employee master, and so on per `docs/sprint-plan.md`.

---

## 10. Key decisions log

| Date | Decision | Where |
|---|---|---|
| Sprint 1 | Spring Boot microservices, Maven multi-module (Gradle removed at the user's request) | ADR 0008 |
| Sprint 1 | Shared-schema multi-tenancy with `tenant_id`, Hibernate `@TenantId` and the statement guard | ADR 0001 |
| Sprint 1 | Database per service on MySQL (originally planned differently; switched at the user's request) | ADR 0002 |
| Sprint 1 | Standard API envelope and error format | ADR 0004 |
| Sprint 1 | UUIDv7 ids, effective dating, service boundaries | ADR 0007, 0005, 0006 |
| 2026-11-28 | **No Kafka**: transactional outbox; later **HTTP push** chosen for cross-service events (user: "option 1, start HTTP push") | ADR 0003 |
| 2026-11-28 | **No Keycloak**: HRMS issues its own tokens through identity-service on Spring Authorization Server (user: "option 1") | ADR 0009 |
| 2026-11-28 | Set-password page served by identity-service, not the SPA (security) | §6 |
| 2026-11-28 | **Ant Design 6** for all UI (user choice) | §2 rule 9 |
| 2026-11-28 | Tokens kept in memory in the SPA; silent re-login using the identity-service session | §4.3 |

---

## 11. Running everything locally (Windows, Git Bash)

```bash
# MySQL (keep running)
"/d/hrms-new-management-system/.tools/mysql/mysql-8.4.11-winx64/bin/mysqld.exe" \
  --defaults-file="d:/hrms-new-management-system/.tools/mysql/my.ini" --console

# Backend build (stop running services first — Windows locks their jars)
export JAVA_HOME="/d/hrms-new-management-system/.tools/jdk/jdk-21.0.13.1+2"
cd /d/hrms-new-management-system/backend && ./mvnw verify          # or -pl services/<svc> -am

# Services (each in its own terminal), from backend/
"$JAVA_HOME/bin/java" -jar services/hello-service/target/hello-service.jar        # :8081
"$JAVA_HOME/bin/java" -jar services/platform-service/target/platform-service.jar  # :8082
"$JAVA_HOME/bin/java" -jar services/identity-service/target/identity-service.jar  # :8083
"$JAVA_HOME/bin/java" -jar gateway/target/gateway.jar                            # :8080

# Frontend
export PATH="/d/hrms-new-management-system/.tools/node/node-v22.23.5-win-x64:$PATH"
cd /d/hrms-new-management-system/frontend && npm run dev -- --host 127.0.0.1 --strictPort   # :5173
npm test   |  npm run typecheck  |  npm run lint  |  npm run build  |  npx prettier --check src
```

**Backend integration tests against the local MySQL:**

```bash
export HRMS_TEST_DB_URL="jdbc:mysql://127.0.0.1:3306/hrms_libtest?sslMode=DISABLED&allowPublicKeyRetrieval=true"
export HRMS_TEST_DB_USER=root HRMS_TEST_DB_PASSWORD=root_local
./mvnw -q -pl services/identity-service -am verify -Dsurefire.timeout=450 > /tmp/x.log 2>&1
```

Write the output to a log file and use `timeout`. A piped `grep` once made a slow run look hung and left an orphan Maven process.

**Get a token from the command line:** `bash .tools/login.sh owner@hrms.local Owner@12345`.

**Accounts**

| Account | Password | What it is |
|---|---|---|
| `owner@hrms.local` | `Owner@12345` | Platform owner |
| `admin@acme.local` | `Admin@12345` | Demo tenant admin (Acme) |
| `alice@umbrella.in` | `Harbour-Lights-42` | Umbrella Corporation admin, activated through an invitation |

### Windows gotchas (all learned the hard way)

- **Vite can cache a newly created file as empty.** The page goes blank with "module does not provide an export named X", while unit tests and the build still pass. After creating files while Vite is running, check them with `curl http://localhost:5173/src/<file>`, or restart Vite.
- **Stopping a background `npm run dev` or `java -jar` wrapper leaves the real process running.** It keeps the port, or locks the jar. Find it with `netstat -ano | grep :5173` (or the service's port) and stop the process.
- **Ant Design in jsdom is slow and flaky by default.** `src/test/setup.ts` (fast `getComputedStyle`, 8 s async timeout) and `theme.ts` (animations off when the mode is `test`) fix this.
  - In tests, pagination clicks must target the link inside the page item.
  - Previous/Next have no `title` attribute in antd 6.
  - Use `desktopScreen()` for desktop layouts.
- **antd `Form` needs `noValidate`.** Otherwise an invalid `type=email` value makes the browser silently block submit. This was a real bug, found and fixed.
- **Antd 6 renamed props.** Use Alert `title` (not `message`), Space `orientation` and `separator` (not `direction` and `split`), Modal `destroyOnHidden` and `mask={{closable}}`, Card `variant`, Divider `orientation="vertical"` and `titlePlacement`, Timeline items with `title` and `content`, and Table pagination `placement`.
- **Shell heredocs** with mixed quotes sometimes fail in the tool environment. Use file-writing tools for multi-line content.

---

## 12. How work is verified

1. **Backend:** `./mvnw verify` per module runs unit and integration tests on MySQL, ArchUnit, Checkstyle and Spotless. Every new feature gets integration tests. For example, identity-service has 39 tests and platform-service about 68.
2. **Frontend:** 61 Vitest component and unit tests. Tests render pages with the real `Providers`, a data router and a fake backend (`mockApi`).
3. **Browser end to end (required by the user):**
   - Headless **Edge** (`C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe --headless=new --remote-debugging-port=N --user-data-dir=<tmp>`), driven by small Node 22 DevTools-protocol scripts with **real mouse and keyboard input** (`Input.dispatchMouseEvent`, `Input.insertText`, `Input.dispatchKeyEvent`).
   - The scripts sign in through the real identity page, then exercise every function.
   - Paging over 137 tenants is tested by intercepting the list request (`Fetch.enable` + `Fetch.fulfillRequest`), so the database isn't filled with fake tenants.
   - Screenshots (`Page.captureScreenshot`) are reviewed on desktop, phone (390×844) and dark mode (`Emulation.setEmulatedMedia`).
   - The last run passed **60 of 60 checks, five runs in a row**.
   - **These scripts lived in a temporary scratch folder and are not in the repo.** Recreate them, ideally as **Playwright** tests under `frontend/e2e/`, before or alongside the next feature.
   - Lessons for writing them: wait for the old page to be gone after a reload; wait for the table to finish loading before reading rows; wait out drawer animations; wait for text that is unique to the target page.

---

## 13. Local data state (development database)

| Item | State |
|---|---|
| **Tenants** | Umbrella Corporation `umbrella-corp` (ACTIVE, STARTER); Initech Ltd `initech` (SUSPENDED); Globex Corporation `globex` (SUSPENDED); plus the demo tenant "Acme", which exists only in identity-service (bootstrap) |
| **Umbrella history** | About 11 "E2E check: suspend/reactivate" entries from browser test runs; its name was restored to "Umbrella Corporation" |
| **Invited admins (no password yet)** | `hr.head@globex.in` and `bill.lumbergh@initech.in`; both tenants are suspended, so they couldn't log in anyway |
| **Activated admin** | `alice@umbrella.in`, password `Harbour-Lights-42` |

---

## 14. Documents in the repo worth reading first

| Document | What it covers |
|---|---|
| `docs/sprint-plan.md` | All 40 sprints, acceptance criteria, module coverage, risks |
| `docs/adr/0001…0009` | Architecture decisions; 0003 and 0009 are the most important recent ones |
| `docs/frd/01-platform.md`, `02-organization.md`, `03-authentication-access.md`, `06-core-hr.md` | Functional requirements |
| `docs/architecture/permission-catalog.md` | Permission names, needed for the roles work |
| `docs/architecture/domain-model.md` | Domain model |
| `docs/design/*.sql` | Table template, platform DB and events schema |
| `docs/qa/test-strategy.md` | Test strategy |
| `coding strands.md` | The user's standards (read-only for us) |
| `backend/platform-libs/README.md`, `README.md` | Library overview and run instructions |

---

## 15. Conversation history (condensed)

1. The user shared the 40-module blueprint and asked for a tech stack. Spring Boot microservices were chosen. An implementation plan and the 40-sprint plan (`docs/sprint-plan.md`) were written.
2. **Sprint 1** (foundation). The user rejected Gradle and chose Maven. Repo: `vishladabade-ai/HRMS-SaaS`. The stack was switched to MySQL with a database per service and run locally from portable tools.
3. **Sprint 2:**
   - common-web and common-tenant;
   - common-audit (S2-04) and common-test (S2-06);
   - platform-service with the module catalog (S2-08) and the gateway (S2-07);
   - common-events (S2-05) after the user said "we don't have kafka";
   - security (S2-03, option 1: HRMS-issued tokens, "skip keycloak").
   - S2-09 and S2-10 were deferred.
4. **Sprint 3:**
   - identity-service login server;
   - tenant management in platform-service. The user asked to follow "coding strands.md", then corrected: keep existing responses and code, and use the standards only for new work;
   - HTTP push (option 1).
5. The user asked "you implemented ui?". The answer was "no, only a status page". Then: login + app shell, then the tenant and plan screens.
6. The user reported **"page still showing blank"**. Cause: Vite had cached an empty file. Fixed, and headless-browser checking was adopted.
7. Next steps were listed and the user said **"start your recommended"**. The invitation and set-password flow was built and verified end to end.
8. The user said **"ui not good and pagination also not good, design ui production level, not simple, and test each function yourself"**. They **chose Ant Design**. The whole UI was redesigned on antd 6, a 60-check browser test was run repeatedly, and two real bugs were found and fixed.
9. The user is moving to a new Claude account and asked for this handoff file.

---

## 16. Conventions for new code

**Backend**
- New services copy the structure of platform-service and identity-service: packages `<context>/{api,application,domain,infrastructure}`.
- Flyway migrations are `V<n>__name.sql`, using `docs/design/table-template.sql`.
- Use the `Exceptions.*` classes with stable error codes, and `@RequiresPermission` with catalog permission names.
- Publish events through the outbox inside the transaction.
- Use `@ConfigurationProperties` records.
- Never log tokens or passwords.

**Frontend**
- A feature folder `features/<module>/` with `api.ts` (types + calls through `shared/api/client`), page components using antd and `PageHeader`, and `useApiQuery` for loading.
- Server-side paging, sorting and filtering with URL state, following the `TenantsPage` and `tenantListQuery` pattern.
- antd `Form` with `noValidate`, rules shared with a pure validation module, and server errors mapped with `form.setFields`.
- Lazy routes registered in `App.tsx` with `guarded(page, perms)`; menu entries in `navigation.ts`.
- Tests in `*.test.tsx` using `renderPage`, `mockApi` and `desktopScreen`.

**Before reporting work as done**
- Run tests, lint, typecheck, format and build.
- Check that Vite serves the new modules.
- Run the browser end-to-end checks and review the screenshots.
- Commit locally, excluding "coding strands.md". Tell the user the commit is ready for them to push.

---

## 17. Starter prompt for the new account

> I'm continuing an existing project. Read `docs/HANDOFF.md` in my repository (`d:\hrms-new-management-system`) first. It describes the HRMS SaaS we are building, every decision and rule (Maven only, MySQL per service, no Kafka, no Keycloak, Ant Design 6, I push to git myself, never commit `coding strands.md`), the current state and the next steps. Check the repo against it (`git log --oneline -5`, `git status`), then continue with **Sprint 3 item #2: users and roles** (or tell me if something in the repo doesn't match the handoff). Test every function in a real browser before telling me it's done.

---
---

# PART B — DEVELOPER GUIDE

Everything a developer (human or AI) needs to install, build and write code that matches this project.

## 18. What to install

### 18.1 Required

| Tool | Version | Used for | Where to get it / notes |
|---|---|---|---|
| **Git** | 2.4x+ | Source control | git-scm.com. On Windows, Git for Windows also provides **Git Bash**, which the commands in this guide use. |
| **JDK** | **21** (LTS) | All backend services | Eclipse Temurin 21 (adoptium.net). This machine uses a portable copy: `.tools/jdk/jdk-21.0.13.1+2`. Set `JAVA_HOME`. |
| **Maven** | **3.9.11** via the wrapper | Backend build | **Don't install Maven.** Use `backend/mvnw` (Git Bash) or `backend\mvnw.cmd` (PowerShell). It downloads Maven itself. The build enforces Java ≥ 21 and Maven ≥ 3.9. |
| **MySQL** | **8.4** (LTS; 8.4.11 here) | One database per service | dev.mysql.com, the "Windows (x86, 64-bit), ZIP Archive", or Docker `mysql:8.4`. Config: utf8mb4, `utf8mb4_0900_ai_ci`, `default-time-zone=+00:00`, port 3306. |
| **Node.js** | **22** (LTS; 22.23.5 here) | Frontend build and dev server | nodejs.org. npm comes with Node. |
| **A Chromium browser** | Microsoft Edge (built into Windows) or Chrome | Running the app; headless browser tests | Edge path: `C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe`. |

### 18.2 Recommended

| Tool | Why |
|---|---|
| IntelliJ IDEA (Community or Ultimate) | Java and Spring. Import `backend/pom.xml` as a Maven project and set SDK 21. |
| VS Code | Frontend. Extensions: ESLint, Prettier, EditorConfig. Format on save with Prettier. |
| MySQL Workbench or DBeaver | Look at the per-service databases. |
| Docker Desktop | **Optional.** It enables the Testcontainers fallback and the later observability stack (S2-09). The current setup works without it. |
| Playwright (`npm i -D @playwright/test` + `npx playwright install chromium`) | **Planned.** End-to-end tests, as the coding standards require. Not installed yet. |

### 18.3 Don't install (decided against)

Kafka, Keycloak, Gradle.

`deploy/local/docker-compose.yml` and the DB init script still contain Kafka and Keycloak leftovers from before those decisions. Ignore them, and clean them up when convenient.

### 18.4 First-time setup on a fresh machine

```bash
# 0. Clone
git clone https://github.com/vishladabade-ai/HRMS-SaaS.git hrms-new-management-system
cd hrms-new-management-system

# 1. MySQL: initialise (portable zip) and start; then set root password and create DBs/users
mysqld --defaults-file=.tools/mysql/my.ini --initialize-insecure     # first time only
mysqld --defaults-file=.tools/mysql/my.ini --console                 # keep running
mysql -uroot -h127.0.0.1 -e "ALTER USER 'root'@'localhost' IDENTIFIED BY 'root_local';"
mysql -uroot -proot_local -h127.0.0.1 < deploy/local/mysql/init/01-create-databases.sql
#    → databases hrms_<service>, users <service>_svc / hrms_local (local passwords only)
#    Tests also need: CREATE DATABASE hrms_libtest; (and integration tests create hrms_*_test themselves)

# 2. Dev signing keys for JWTs (git-ignored, local only)
java tools/dev-token/DevToken.java --init          # writes .tools/dev-keys/jwt-private.pem + jwt-public.pem

# 3. Backend
cd backend
./mvnw spotless:apply                              # first time: format
./mvnw verify                                      # build + all tests + checks
cd ..

# 4. Frontend
cd frontend && npm ci && npm run dev               # http://localhost:5173
```

`.tools/mysql/my.ini`:

```ini
[mysqld]
basedir=<repo>/.tools/mysql/mysql-8.4.11-winx64
datadir=<repo>/.tools/mysql-data
port=3306
bind-address=127.0.0.1
character-set-server=utf8mb4
collation-server=utf8mb4_0900_ai_ci
default-time-zone=+00:00
```

**Start order:** MySQL → hello, platform and identity services → gateway → Vite. The commands are in §11.

**New service checklist (database):** add its `CREATE DATABASE`, `CREATE USER` and `GRANT` lines to `deploy/local/mysql/init/01-create-databases.sql`, and run them on your local MySQL.

### 18.5 Environment variables (all have local defaults)

| Variable | Used by | Default |
|---|---|---|
| `DB_HOST` `DB_PORT` `DB_NAME` `DB_USER` `DB_PASSWORD` `DB_POOL_SIZE` | Every service | localhost, 3306, `hrms_<svc>`, `<svc>_svc`, `hrms_local`, 10 |
| `IDENTITY_ISSUER` / `JWT_ISSUER` | identity / gateway and services | `http://localhost:8083` |
| `SIGNING_PRIVATE_KEY_LOCATION`, `SIGNING_PUBLIC_KEY_LOCATION`, `JWT_PUBLIC_KEY_LOCATION`, `JWT_JWKS_URI` | Token signing and checking | `file:../.tools/dev-keys/*.pem` |
| `WEB_REDIRECT_URIS`, `WEB_POST_LOGOUT_URIS`, `ALLOWED_ORIGINS` | identity, gateway | `http://localhost:5173/...` |
| `IDENTITY_BOOTSTRAP`, `PLATFORM_ADMIN_EMAIL/PASSWORD`, `DEMO_TENANT_*` | identity first-start data | Enabled locally; shared environments set it only for the first deployment, with secrets from a vault |
| `PLATFORM_EVENTS_SECRET` (receiver), `IDENTITY_EVENTS_SECRET` + `IDENTITY_EVENTS_URL` (sender) | HTTP event push | `local-dev-platform-events-secret`, `http://localhost:8083/internal/events` |
| `INVITE_ACCEPT_URL`, `WEB_APP_URL`, `INVITE_LOG_LINKS` | Invitations | `http://localhost:8083/invite`, `http://localhost:5173/`, `true` (**must be false outside local**) |
| `HRMS_TEST_DB_URL`, `HRMS_TEST_DB_USER`, `HRMS_TEST_DB_PASSWORD` | Integration tests on local MySQL | Unset means Testcontainers (needs Docker) |
| `VITE_IDENTITY_URL`, `VITE_OAUTH_CLIENT_ID`, `VITE_API_BASE_URL` | Frontend build | `http://localhost:8083`, `hrms-web`, `''` (same origin; Vite proxies `/api` to the gateway on :8080) |

---

## 19. Which stack each part uses

### 19.1 Backend: common to every service

| Concern | Technology |
|---|---|
| Language / runtime | Java 21, virtual threads enabled (`spring.threads.virtual.enabled=true`) |
| Framework | Spring Boot 3.5.6 (web MVC, validation, data JPA, actuator), Spring Cloud 2025.0.0 |
| Persistence | MySQL 8.4 + Hibernate 6 (`ddl-auto: validate`, `open-in-view: false`, UTC) + Flyway 11.20.3 |
| API docs | springdoc-openapi 2.8.9 (`@Tag`, `@Operation`) |
| Mapping | MapStruct 1.6.3 (available; records and hand-written mappers are also used) |
| Shared libs | common-web, common-tenant, common-audit, common-events, common-security, common-test (§4.2) |
| Quality | Spotless with **Palantir Java Format** (2.44.5), Checkstyle 10.26.1 (`backend/config/checkstyle/checkstyle.xml`), JaCoCo 0.8.13, ArchUnit 1.4.1 |
| Tests | JUnit 5, AssertJ, Spring Boot Test, MockMvc, Testcontainers 1.21.3, or local MySQL |
| Observability (now) | Actuator `health`, `info`, `prometheus`. OpenTelemetry and the rest come with S2-09. |

### 19.2 Per service

| Service | Extra stack | Owns |
|---|---|---|
| **gateway** (:8080) | **Spring Cloud Gateway (WebFlux, reactive)**, OAuth2 resource server, rate limiter (in memory locally, Redis in production) | Routing `/api/v1/<svc>/**`, JWT check, identity headers, CORS, security headers, error envelope |
| **identity-service** (:8083) | **Spring Authorization Server 1.5.2**, Spring Security form login, **Thymeleaf** (server-rendered `/invite`, and later the login and MFA pages), JDBC OAuth2 authorization service, bcrypt (`{bcrypt}` delegating encoder) | Users, roles, permissions, invitations, login, tokens, tenant status copy |
| **platform-service** (:8082) | Standard stack | Tenants, plans, module catalog, subscriptions, entitlements; sends tenant events |
| **hello-service** (:8081) | Standard stack | Sample / health only |
| Planned **audit-service**, **config-service**, then **organization**, **core-hr**, **workflow**, **document**, **notification**, **time**, **payroll** … | Standard stack. Document storage: S3-compatible (SeaweedFS locally). Email: the notification service. | Databases are already listed in the init script |

### 19.3 Frontend

| Concern | Technology |
|---|---|
| Language | TypeScript 5.8 (strict, `noUncheckedIndexedAccess`), React 18.3 |
| Build / dev server | Vite 6.3 (`/api` proxy to the gateway), `@` alias = `src/` |
| UI kit | **Ant Design 6.7.0** + `@ant-design/icons` 6.3.4 (theme in `src/app/theme.ts`, en-GB locale) |
| Routing | react-router-dom 6.30.1 data router (`createBrowserRouter`), lazy routes, v7 future flags |
| Auth | Own OIDC code + PKCE implementation (`src/shared/auth`); tokens in memory |
| HTTP | One client, `src/shared/api/client.ts` (fetch); `useApiQuery` hook |
| Tests | Vitest 3.2, jsdom 26, Testing Library (React 16, jest-dom 6); headless-Edge browser checks (moving to Playwright) |
| Quality | ESLint 9 (typescript-eslint, react-hooks, react-refresh), Prettier 3.5 (`singleQuote`, `trailingComma: all`, `printWidth: 100`) |
| Planned | i18n, generated API client (orval, from OpenAPI), Playwright e2e |

### 19.4 Repo-wide

- `.editorconfig`: UTF-8, LF line endings, 2-space indent (4 for Java and XML), final newline.
- CI in `.github/workflows/ci.yml`: backend Spotless check, then `mvnw verify`, with Java 21. The frontend lints, typechecks, tests and builds.

---

## 20. Backend coding guidelines (every service)

### 20.1 Module and package layout

```
backend/services/<name>-service/
  pom.xml                              (parent: backend/pom.xml; depends on the needed common-* libs)
  src/main/java/com/hrms/<name>/
    <Name>ServiceApplication.java      (@SpringBootApplication @ConfigurationPropertiesScan)
    <context>/api/                     REST controllers, request records, page controllers
    <context>/application/             use-case services (@Service, @Transactional), views/records,
                                       ports such as InvitationSender, @ConfigurationProperties
    <context>/domain/                  entities, value objects, repositories (Spring Data), rules
    <context>/infrastructure/          technical adapters: security config, event handlers, senders
  src/main/resources/
    application.yml                    every setting with a ${ENV_VAR:local-default}
    db/migration/V<n>__<what>.sql      Flyway; never edit a released migration, add a new one
    templates/                         (identity only) Thymeleaf pages
  src/test/java/...                    *Test (unit), *IntegrationTest / *ApiTest (Spring + MySQL), ArchitectureTest
```

**Layer rules (enforced by ArchUnit; the build fails if broken)**
- `api` → `application` → `domain`.
- `api` must **not** import `domain` classes. Return application views or records instead.
- `infrastructure` is used only by Spring wiring.
- No field injection. Use constructor injection.
- No `System.out`, no java.util.logging.

### 20.2 API design (ADR 0004)

- **URLs:** `/api/v1/<service>/<plural-resource>` and `/{id}`. Actions are `POST /{id}/actions/<verb>`. Sub-resources look like `/{id}/status-history`.
- **Responses:** always `ApiResponse.of(x)` or `ApiResponse.page(page)`. Never return entities.
- **Requests:** records with Bean Validation (`@NotBlank`, `@Size`, `@Pattern(message = "...")`, `@Valid` for nested objects). Field errors come back as `VALIDATION_FAILED` (400) with `details[{field,code,message}]`. Nested paths look like `primaryAdmin.email`.
- **Business errors:** throw `Exceptions.*` with a **stable UPPER_SNAKE code**, declared as a `public static final String` on the service. For example `TENANT_CODE_TAKEN` (409), `TENANT_CODE_RESERVED` (422), `INVALID_STATUS_TRANSITION` (409) and `USER_NOT_INVITED` (409). The frontend maps these codes to fields.
- **Lists:** take a `PageQuery` declared with `@QuerySpec(sortable=…, filterable=…, defaultSort="createdAt,desc", searchable=true)`. Default size is 20, maximum 200. **Never load unbounded lists.**
- **Concurrency:** editable resources return `version`. PATCH requires it, and a stale version returns 409 `VERSION_CONFLICT`.
- **Permissions:** `@RequiresPermission({"module.feature.action", …})` (any of). Names come from `docs/architecture/permission-catalog.md`. `platform.*` permissions are for platform users only.
- **Documentation:** annotate with `@Tag` and `@Operation(summary = "... (FRD id)")`.
- **Internal endpoints** (`/internal/**`) are never routed by the gateway. They are authenticated by HMAC (events), not user tokens, and listed in `hrms.security.public-paths`.

### 20.3 Persistence and tenancy (ADR 0001, 0002, 0007)

- Entities extend `TenantAuditedEntity` (tenant data) or `AuditedEntity` (platform or cross-tenant data). Ids are UUIDv7, assigned on construction and stored as `BINARY(16)`.
- **Every tenant table has `tenant_id`.** Queries go through Hibernate's `@TenantId`. Native SQL must include `tenant_id`, or be marked `@TenantSafeNativeQuery(reason = "…")` after review.
- **Never trust a `tenant_id` sent by the client.** It comes from the token (`TenantContext`).
- **Migrations:** follow `docs/design/table-template.sql`. Include `created_at`, `created_by`, `updated_at`, `updated_by`, `version`, `deleted_at` (soft delete); utf8mb4; `DATETIME(6)` in UTC; `CHECK` constraints for enums; indexes for common filters and sorts.
- **Schema validation is strict.** `CHAR(n)` needs `columnDefinition = "CHAR(n)"`, and integer types must match exactly (TINYINT/SMALLINT vs `int`).
- **Effective-dated data** (organisation, positions, compensation) uses `valid_from` and `valid_to` (ADR 0005).
- **Money:** `DECIMAL` plus currency, exposed as the `Money` record with the amount as a string. Never use float.
- Spring Data repositories must be **top-level interfaces**, not nested.
- **Cross-tenant repositories** (like `user_account`) must take the tenant id explicitly on every tenant-facing method.

### 20.4 Events (ADR 0003)

- Publish with `EventPublisher.publish(type, subject, data[, tenantId])` **inside** the business transaction.
- Type format: `<service>.<aggregate>.<event>.v<n>`, for example `platform.tenant.created.v1`.
- Payloads: add fields freely, since readers ignore unknown ones. A breaking change needs a new `.v2`.
- **Consumers** implement `EventHandler` (`name()`, `handles(type)`, `handle(envelope)`). They must be **idempotent**: "ensure", never blindly create.
- **Cross-service delivery:** a subscription on the sender, plus `receiver.enabled` and a per-source secret on the receiver.
- **Side effects that must not run if the transaction rolls back** (emails, links) run **after commit** (`TransactionSynchronization`).

### 20.5 Security rules

- Passwords use `{bcrypt}` and are never logged. **Never log tokens, invitation links (except the explicit dev-only flag), passwords, or bank, PAN, Aadhaar or payroll data.**
- Store only hashes of one-time tokens. Expire them, and allow one use.
- Public pages need CSRF protection, `Referrer-Policy: no-referrer` and no-store. Answer every invalid-token case the same way, so nothing can be probed.
- Lock accounts after 5 failed logins for 15 minutes. Wrong password and unknown user must look the same.
- **Jackson gotcha:** anything stored through the authorization server goes through Spring Security's Jackson allowlist. Use `ArrayList` and `HashMap`, never `List.of()` or `List.copyOf()`.

### 20.6 Configuration and logging

- Bind settings with `@ConfigurationProperties` **records** under `hrms.<area>`, with `@DefaultValue`. Every external value is `${ENV:default}`.
- Use SLF4J with a `private static final Logger log` (Checkstyle allows the name `log`). Log ids, not personal data.

### 20.7 Backend tests

| Kind | How | Example |
|---|---|---|
| Domain rules | Plain JUnit, no Spring | `InvitationRulesTest`, `TenantDomainTest` |
| API and integration | `@HrmsIntegrationTest(properties = "hrms.test.database=hrms_<svc>_test")` + `@AutoConfigureMockMvc` on real MySQL | `TenantApiTest`, `InvitationIntegrationTest` |
| Tokens in tests | `TestJwt` (services), or identity's own `JWKSource` + `NimbusJwtEncoder` (inside identity) | |
| Architecture | `ArchitectureTest` with `HrmsArchitectureRules` + `HrmsTenantArchitectureRules` | Every service has one |

- Test the **behaviour and security edges**: 401/403, tenant isolation, invalid input, conflicts, idempotency.
- Run with log files and timeouts (§11). Stop running services before packaging, because Windows locks the jars.

---

## 21. Frontend coding guidelines

### 21.1 Structure and placement

```
src/app/            app-wide: Providers, theme, router (App.tsx), shell (layout + navigation.ts)
src/shared/         reusable, module-agnostic: api/ (client, useApiQuery), auth/, ui/, hooks/
src/features/<module>/   one folder per HR module: api.ts, <Thing>Page.tsx, dialogs, pure logic (*.ts), tests, fixtures
src/pages/          app-level pages (Home, SignIn, NotFound, SystemStatus)
src/test/           test setup and helpers (render, mockApi, screen sizes, fake tokens)
```

- **One concern per file.** Component files export only components. Hooks, contexts and helpers go in `.ts` files, otherwise the react-refresh lint rule fails.
- Import through the `@/` alias.

### 21.2 Data access

- **Every** HTTP call goes through `shared/api/client.ts` (`api.get`/`post`/`patch`/…). It adds the token, a timeout and cancellation, shares identical in-flight GETs, and turns failures into `ApiError` with a `kind`, `code`, `details` and `traceId`.
- Each module defines its types and calls in `features/<module>/api.ts`. The types mirror the API exactly; money amounts are strings.
- Load data with `useApiQuery(key, fetcher)`. The key holds every input (page, filters), so a change cancels the outdated request, and old data stays visible while the next page loads.
- Never put tokens or sensitive personal data in localStorage or sessionStorage.

### 21.3 UI rules (Ant Design)

- Use antd components for everything: **Table** (lists), **Form** (forms), **Modal** and **Popconfirm** (confirmations), **Descriptions**, **Statistic**, **Tag**, **Timeline**, **Result**, **Empty**, **Skeleton**, and **message** through `useToast()`. Don't hand-roll tables, pagination or dialogs.
- **Every page** starts with `PageHeader` (breadcrumb, title, subtitle, tags, actions) and is a lazy route in `App.tsx`, wrapped as `guarded(<Page />, [permissions])`. Menu entries go in `navigation.ts` with `anyPermission` and `userType`.
- **Every API-driven area** shows a loading state (Skeleton, or the Table's `loading`), an empty state with a next action, and an error state (`ErrorState`: message, trace reference, "Try again"). A spinner must never run forever.
- **Lists** page, sort, filter and search **on the server**:
  - numbered pagination with `showSizeChanger` (10/20/50/100), `showQuickJumper` when there are many pages, and `showTotal` ("x–y of N items");
  - search debounced with `useDebouncedValue`;
  - list state kept **in the URL** (1-based page), read through a pure `read<Thing>Query` function with safe fallbacks;
  - `dataSource` sliced to the page size;
  - the narrowest columns hidden on phones (`responsive`);
  - clicking a row opens the item.
  Copy `TenantsPage` and `tenantListQuery.ts`.
- **Forms:**
  - `<Form noValidate>` (otherwise native `type=email` checks silently block submit);
  - rules from a **pure validation module** that mirrors the backend request rules (one source of truth);
  - server errors mapped to fields with `form.setFields` (error code → field, and field paths → form names);
  - a form-level `Alert` for anything else;
  - the submit button shows `loading`, and a second submit is ignored;
  - `useUnsavedChangesWarning(dirty)`, where dirty compares the live values with the initial ones;
  - Clear and Cancel buttons.
  Copy `RegisterTenantPage` and `registerTenantForm.ts`.
- **Dangerous actions** (suspend, delete) use a danger button, a confirmation (Modal or Popconfirm), and a required reason where the backend audits it.
- **Permissions:** hide actions the user can't perform (`hasPermission`). The backend still enforces everything. A forbidden page shows the 403 `Result`.
- **Status** is shown with `StatusBadge` (colour plus icon plus text, never colour alone). Codes display through `humanize` or `moduleLabel`.
- **Accessibility:** labelled inputs (Form.Item label), `aria-label` on icon-only buttons, keyboard-reachable controls, and a skip link (already in the shell).
- **Responsive:** check 390 px phone width and 1440 px desktop. **Dark mode** follows the OS through the theme, so use theme tokens (`theme.useToken()`), never hard-coded greys.
- **Ant Design 6 prop names:** Alert `title`, Space `orientation`/`separator`, Modal `destroyOnHidden` + `mask={{closable}}`, Card `variant`, Divider `orientation`/`titlePlacement`, Timeline items `{title, content}`, Table pagination `placement`. Watch the console for deprecation warnings.

### 21.4 Frontend tests

- **Pure logic** (rules, query parsing, formatting): plain Vitest tests.
- **Screens:**
  - render with `renderPage` or `renderRoutes` (real `Providers` + data router), fake the backend with `mockApi({...})`, and call `desktopScreen()` for desktop layouts;
  - query by role and label, as a user would;
  - antd specifics: open a Select with `mouseDown` on the combobox, then click `.ant-select-item-option[title=…]`; click the **link inside** a pagination item.
- **Browser end to end** (required before saying "done"): sign in through the real identity page, then exercise every function with real input, plus screenshots for desktop, phone and dark mode. See §12. Planned as Playwright under `frontend/e2e/`.
- **Commands:** `npm test`, `npm run typecheck`, `npm run lint`, `npx prettier --check src`, `npm run build`.

---

## 22. Git workflow

- Work on `main` locally, as so far, unless the user asks for branches. **Commit locally; the user pushes.**
- Stage explicit paths. **Never stage `coding strands.md`, `.tools/`, `.env*`, `*.pem` or `dist/`.**
- **Commit message:** a first line like `Sprint N: <what>` or `<Area>: <what>`; a body listing what changed and why, the tests, and any bugs found; and a final line `Co-Authored-By: Claude …`.
- On Windows, "LF will be replaced by CRLF" warnings are expected and harmless (see `.gitattributes`).

---

## 23. Definition of done (every task)

1. The feature meets its FRD and acceptance criteria. Permissions and tenant isolation are respected.
2. **Backend:** `./mvnw -pl <module> -am verify` is green: tests, ArchUnit, Checkstyle, Spotless.
3. **Frontend:** tests, typecheck, lint, Prettier and build are all green, with no new console warnings.
4. **Browser check:** every new function exercised in headless Edge (later Playwright), with screenshots reviewed (desktop, phone, dark).
5. Vite serves the new modules (no empty-file cache), and the running services are restarted on the new jars.
6. Docs updated where behaviour changed: ADR, README, permission catalog, this handoff.
7. Committed locally, excluding the user's files. The user is told what changed, how it was verified, any data changed in the local database, and what's next.

---

## 24. Quick reference: ports, URLs, accounts

| What | Value |
|---|---|
| App | http://localhost:5173 |
| Gateway / API | http://localhost:8080/api/v1/... |
| Identity (login, OIDC discovery, invite page) | http://localhost:8083 (`/.well-known/openid-configuration`, `/login`, `/invite?token=`) |
| Platform service / Hello service | :8082 / :8081 (call them through the gateway) |
| MySQL | 127.0.0.1:3306, root / `root_local`; `<svc>_svc` / `hrms_local` |
| Platform owner | `owner@hrms.local` / `Owner@12345` |
| Demo tenant admin | `admin@acme.local` / `Admin@12345` |
| Umbrella admin | `alice@umbrella.in` / `Harbour-Lights-42` |

All passwords here are **local development defaults only**.

---

## 25. Files the new session should read first (in order)

1. This file.
2. `coding strands.md` (the user's standards).
3. `docs/sprint-plan.md` (Sprint 3 onward).
4. `docs/adr/0003-event-driven-communication.md` and `docs/adr/0009-authentication-hrms-issued-tokens.md`.
5. `docs/frd/03-authentication-access.md` and `docs/architecture/permission-catalog.md` (for the next item, users and roles).
6. Code patterns:
   - backend: `services/platform-service/.../tenant/` and `services/identity-service/.../account/`;
   - frontend: `src/features/platform/` (`TenantsPage`, `RegisterTenantPage`, `TenantDetailPage`).
