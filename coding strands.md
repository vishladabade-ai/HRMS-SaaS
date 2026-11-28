# HRMS Product — Engineering Standards

**Coding, exception handling, logging, monitoring, performance, security and quality guidelines for all 40 modules**

| | |
|---|---|
| **Version** | 2.0 (2026-11-28): aligned with the stack and contracts actually in use |
| **Applies to** | Every backend service, the React frontend, the MySQL databases, background jobs and events, integrations, file handling, reporting and multi-tenant operations |
| **Owner** | Product / engineering lead |
| **Status** | Mandatory for all new work |

### How to use this document

1. **Every module follows the same standards.** Employee, Attendance, Leave, Payroll and Recruitment all use the same exception handling, logging, pagination, security, database, testing and code-quality rules.
2. **Precedence.** Accepted ADRs in `docs/adr/` are the detailed source of truth for decisions (tenancy, API contract, events, identifiers, authentication). This document states the rules and points to the ADRs. If the two ever differ, the ADR wins and this document gets corrected.
3. **Existing code is not refactored to match this document.** Contracts already implemented (response format, error codes, paging parameters) stay as they are. Apply these standards to new code and to gaps.
4. **Enforce rather than only document.** Formatting, linting, architecture rules and tests run in the build and in CI. Section 20 is the pull-request checklist.

---

## Contents

0. [Technology baseline](#0-technology-baseline)
1. [Standards catalog](#1-standards-catalog)
2. [Exception & error handling](#2-exception--error-handling-standards)
3. [Logging](#3-logging-standards)
4. [Pagination, filtering & sorting](#4-pagination-filtering--sorting-standards)
5. [API development](#5-api-development-standards)
6. [Database design & transactions](#6-database-design--transaction-standards)
7. [Monitoring & observability](#7-monitoring--observability-standards)
8. [Performance & scalability](#8-performance--scalability-standards)
9. [Security & data privacy](#9-security--data-privacy-standards)
10. [Code quality & architecture](#10-code-quality--architecture-standards)
11. [Testing](#11-testing-standards)
12. [Frontend development](#12-frontend-development-standards)
13. [File & document management](#13-file--document-management-standards)
14. [Background jobs & events](#14-background-job--event-standards)
15. [Data integrity, audit & business rules](#15-data-integrity-audit--business-rule-standards)
16. [Deployment, CI/CD & environments](#16-deployment-cicd--environment-standards)
17. [Backup & disaster recovery](#17-backup--disaster-recovery-standards)
18. [Multi-tenant SaaS](#18-multi-tenant-saas-standards)
19. [Engineering tools](#19-engineering-tools)
20. [Mandatory pull-request checklist](#20-mandatory-pull-request-checklist)
21. [Governance, definition of done & non-negotiables](#21-governance-definition-of-done--non-negotiable-standards)

---

# 0. Technology baseline

| Layer | Technology |
|---|---|
| Backend | **Java 21**, **Spring Boot 3.5** microservices, Spring Cloud Gateway, Maven multi-module (wrapper `backend/mvnw`) |
| Identity | identity-service on **Spring Authorization Server** (OAuth 2.1 / OIDC, HRMS-issued JWTs; ADR 0009) |
| Database | **MySQL 8.4**, **one database and one user per service** (ADR 0002), Flyway migrations, Hibernate 6 / JPA |
| Events | **Transactional outbox in MySQL**, with cross-service delivery by **signed HTTP push** (ADR 0003). No Kafka; a broker can be added later without code changes. |
| Frontend | **React 18 + TypeScript**, **Vite**, **Ant Design 6**, react-router |
| Storage | S3-compatible object storage (SeaweedFS locally, S3 in AWS) |
| Runtime | Docker images, Kubernetes on AWS (ap-south-1), Helm, Argo CD, Terraform (`deploy/`) |

Shared backend libraries (`backend/platform-libs/`) implement most of these standards once, so services must use them instead of re-implementing:

| Library | Provides |
|---|---|
| `common-web` | Responses, errors, paging |
| `common-tenant` | Tenant isolation |
| `common-audit` | Base entities and the audit trail |
| `common-events` | Outbox and event handlers |
| `common-security` | Token checks and permissions |
| `common-test` | Test kit and architecture rules |

---

# 1. Standards catalog

| # | Standard | Covers |
|---|---|---|
| 01 | Exception & error handling | Centralised exceptions, standard API errors, error codes |
| 02 | Logging | Structured logs, correlation IDs, log levels, redaction |
| 03 | Pagination & data retrieval | Server-side paging, filtering, sorting, search |
| 04 | API development | URLs, contracts, versioning, validation, documentation |
| 05 | Database | Schema, migrations, indexes, constraints, transactions, concurrency |
| 06 | Monitoring & observability | Metrics, dashboards, tracing, alerts |
| 07 | Performance & scalability | Caching, background processing, load targets |
| 08 | Security & privacy | Authentication, authorisation, tenant isolation, personal-data protection |
| 09 | Code quality & architecture | Layers, naming, maintainability, static analysis |
| 10 | Testing | Unit, integration, API, end-to-end, load and security tests |
| 11 | Frontend | API client, UI states, forms, tables, accessibility |
| 12 | Files & documents | Secure upload, download, storage |
| 13 | Background jobs & events | Retries, idempotency, outbox, job monitoring |
| 14 | Data integrity & audit | History, soft delete, business rules, reconciliation |
| 15 | Deployment & DevOps | Environments, CI/CD, releases, rollback |
| 16 | Backup & disaster recovery | Backup, restore, RPO and RTO |
| 17 | Multi-tenancy | Isolation rules for every layer |

---

# 2. Exception & Error Handling Standards

**Mandatory.** Every module uses the **centralised exception handling in `common-web`** (`GlobalExceptionHandler`). Never implement a different error-handling approach in a controller.

### 2.1 Exception categories and HTTP status

The authoritative list is ADR 0004. Throw the matching exception from `common-web` (`Exceptions.*`) with a **stable error code**.

| Category | Example | HTTP | Error code (examples) |
|---|---|---|---|
| Validation error (field rules) | Missing name, bad email format | **400** | `VALIDATION_FAILED` (with `details`) |
| Bad request (malformed) | Invalid JSON, bad query syntax | 400 | `MALFORMED_REQUEST`, `INVALID_QUERY` |
| Authentication error | Missing, invalid or expired token | 401 | `UNAUTHENTICATED`, `INVALID_TOKEN` |
| Authorisation error | Missing permission; module not in plan | 403 | `PERMISSION_DENIED`, `MODULE_NOT_ENTITLED` |
| Not found | Employee not found, **or it belongs to another tenant** | 404 | `NOT_FOUND`, `<ENTITY>_NOT_FOUND` |
| Conflict | Duplicate code, stale version, invalid state change | 409 | `DUPLICATE`, `VERSION_CONFLICT`, `INVALID_STATUS_TRANSITION` |
| Business rule violation | Approve own request; insufficient leave balance | **422** | `LEAVE_BALANCE_INSUFFICIENT`, `TENANT_CODE_RESERVED` |
| Payload too large | Upload over the limit | 413 | `PAYLOAD_TOO_LARGE` |
| Rate limit exceeded | Too many requests | 429 | `RATE_LIMITED` |
| External service error | Payment or identity provider failed | 502 | `EXTERNAL_SERVICE_ERROR` |
| Service unavailable | Database or dependency down | 503 | `SERVICE_UNAVAILABLE` |
| Gateway timeout | Upstream timeout | 504 | `UPSTREAM_TIMEOUT` |
| Internal error | Unexpected failure | 500 | `INTERNAL_ERROR` |

- **Field validation is 400; business rules are 422.**
- **Never reveal that another tenant's record exists.** Answer 404, not 403.
- **Error codes** are `UPPER_SNAKE_CASE`, stable forever once released, and declared as constants (`public static final String TENANT_CODE_TAKEN`). The frontend maps codes to fields and messages, so **changing a code is a breaking change**.

### 2.2 Centralised exception handling (where it lives)

```
backend/platform-libs/common-web/src/main/java/com/hrms/common/web/error/
 ├── HrmsException.java            base: HTTP status + code + message + field details
 ├── Exceptions.java               BadRequest, PermissionDenied, NotFound, Conflict, BusinessRule
 ├── ErrorCodes.java               shared codes (VALIDATION_FAILED, NOT_FOUND, VERSION_CONFLICT, …)
 ├── ApiError.java / ApiFieldError.java / ApiErrorResponse.java
 └── GlobalExceptionHandler.java   one @RestControllerAdvice for every service
```

Rules:

1. All unhandled exceptions reach the global handler. Controllers don't catch them just to re-format.
2. Business exceptions carry meaningful, stable error codes.
3. Validation errors identify the affected field (`details[].field`, using nested paths such as `primaryAdmin.email`).
4. Database errors become safe application errors: a unique-key violation becomes `DATA_CONFLICT`/409, and a deadlock is retried, then 503.
5. External API failures are handled separately, with timeouts, bounded retries and a clear 502/504.
6. Never return raw exception messages, SQL or stack traces to clients.
7. Log **unexpected** exceptions once, with the stack trace, at the boundary. Don't log the same exception in every layer.
8. Preserve the original exception (`new XException(msg, cause)`).
9. Every API returns the same error contract (§2.3).
10. Never swallow an exception silently. If you catch, handle, translate or rethrow it.

### 2.3 Standard API error response (ADR 0004, implemented)

```json
{
  "error": {
    "code": "VALIDATION_FAILED",
    "message": "Validation failed",
    "details": [
      { "field": "primaryAdmin.email", "code": "EMAIL", "message": "must be a well-formed email address" }
    ]
  },
  "traceId": "8ef9477b-1db6-4136-8cfd-981df1daf764"
}
```

- `details` appears only for field-level problems.
- `traceId` is the same id that appears in the logs and traces, and in the UI as "Reference" so support can find the request.
- JSON properties are **camelCase**.
- Error responses never contain personal or sensitive data.

### 2.4 Critical exception scenarios to handle

Database connection failure · transaction rollback · duplicate insert · foreign-key violation · deadlock and lock timeout · optimistic-lock conflict · external API timeout · invalid JSON · missing required fields · expired token · cross-tenant access attempt · module not entitled · missing file · unsupported file type · file too large · background job failure · event delivery failure (goes to `DEAD` after retries) · concurrent update · unexpected nulls · memory exhaustion · network interruption.

---

# 3. Logging Standards

**Mandatory.** Use centralised, structured logging through **SLF4J**. In shared environments the output is JSON. Never use `System.out` or `printStackTrace` (the architecture rules fail the build).

### 3.1 Log levels

| Level | Use for |
|---|---|
| DEBUG | Detailed diagnostics; off in production by default |
| INFO | Significant successful business operations (tenant registered, payroll run finished) |
| WARN | Recoverable problems and unusual activity (account locked, retry scheduled) |
| ERROR | Failed operations that need attention. Severe failures are ERROR **plus an alert** (§7.6); SLF4J has no CRITICAL level. |

### 3.2 Mandatory log fields

Put request context in the logging MDC so every line carries it automatically. `common-web` and the gateway already set `traceId` and `correlationId` (header `X-Correlation-Id`).

```json
{
  "timestamp": "2026-11-28T00:00:00.000Z",
  "level": "ERROR",
  "service": "core-hr-service",
  "logger": "com.hrms.corehr.employee.application.EmployeeService",
  "traceId": "8ef9477b-…",
  "correlationId": "c0a8…",
  "tenantId": "0193f2c4-…",
  "userId": "01a22087-…",
  "httpMethod": "PATCH",
  "path": "/api/v1/employees/{id}",
  "status": 409,
  "durationMs": 245,
  "errorCode": "VERSION_CONFLICT",
  "message": "Employee update rejected: stale version"
}
```

**Never log** passwords, access, refresh or ID tokens, invitation and reset links, one-time codes, bank account numbers, PAN, Aadhaar, salary or payroll amounts, medical data, or document contents. Log **ids, not personal data**. For example, log `userId=…`, not the email address.

### 3.3 Logging best practices

- Use structured JSON logs in shared environments, and readable logs locally.
- Use UTC timestamps.
- Carry the correlation and trace id across services; the HTTP push and outbox propagate them.
- Include tenant and service context through the MDC.
- Log API duration, and slow SQL above a threshold.
- Log failed database operations safely: the error code and entity, not the parameters.
- Separate **application**, **security** and **audit** streams. Business audit lives in the audit trail (§15), not in logs.
- Use asynchronous appenders. A logging failure must never break a business transaction.
- Mask or redact sensitive values. Use `@Sensitive` on entity fields that must never appear in audit diffs.
- Log a given exception once.
- Rotate and retain logs according to policy (§17).

### 3.4 What to log

| Operation | What to log |
|---|---|
| Login | Success or failure, user id, IP and client; lockouts (never the password) |
| Employee creation | Created event (id, tenant, actor) |
| Salary update | Audit event without the amounts in logs |
| Leave approval | Approver and decision |
| Payroll processing | Run id, scope, status, counts, duration |
| File upload | File id, type, size, result |
| API failure | Error code, plus the stack trace internally for 5xx only |
| Permission or role change | Old and new permission set (audit) |
| Tenant access decision | Allowed or denied, and the reason |
| Data export | Who exported what and when (audit) |

Keep security audit trails separate from diagnostic logs. Business audit history must be tamper-resistant and retained according to policy.

---

# 4. Pagination, Filtering & Sorting Standards

**Critical for large HRMS datasets.** Tenants will have 100,000+ employees, millions of attendance rows and years of payroll history. **Never load all records into the browser.**

### 4.1 Server-side pagination (implemented in `common-web`)

Request:

```
GET /api/v1/platform/tenants?page=0&size=20&sort=name,asc&filter=status:eq:ACTIVE&q=acme
```

| Parameter | Meaning |
|---|---|
| `page` | **0-based** page number (the UI shows page 1 to users) |
| `size` | Rows per page: default **20**, maximum **200** |
| `sort` | `field,asc|desc`; can repeat; only whitelisted fields |
| `filter` | `field:op:value`; can repeat. Ops: `eq ne gt gte lt lte like in between null`. `in` and `between` take comma-separated values. |
| `q` | Free-text search over the endpoint's searchable fields |

Response:

```json
{
  "data": [ { "id": "01a220c3-…", "code": "umbrella-corp", "name": "Umbrella Corporation", "status": "ACTIVE" } ],
  "meta": { "page": 0, "size": 20, "totalElements": 125000, "totalPages": 6250 },
  "traceId": "96d8eacb-…"
}
```

Each endpoint declares what is allowed with `@QuerySpec(sortable = …, filterable = …, defaultSort = "createdAt,desc", searchable = true)`. Anything else is rejected with `INVALID_QUERY`, and the client gets told which field was wrong.

### 4.2 Pagination rules

| Standard | Rule |
|---|---|
| Default page size | 20 |
| Maximum page size | 200 (UIs offer 10 / 20 / 50 / 100) |
| Default sort | Explicit and **stable**: add a tie-breaker (`id`) when the sort field isn't unique |
| Very large or append-only data | Cursor (keyset) pagination (§4.4) |
| Total count | Default for normal lists; optional where `COUNT(*)` is expensive |
| Filtering, sorting, search | Always on the server, inside the database query |
| Export | A background job for large datasets (§14) |

### 4.3 Filtering

Multiple filters combine with AND. For example:

```
GET /api/v1/employees?filter=departmentId:in:<id1>,<id2>&filter=status:eq:ACTIVE
    &filter=joiningDate:between:2026-01-01,2026-11-28&q=john&sort=joiningDate,desc
```

Support, where it's relevant to the module:
- multi-column, date-range and multi-select filters (department, branch, status, designation);
- search across **permitted** fields;
- saved filters.

### 4.4 Cursor-based pagination (for attendance, audit, notifications, activity)

```
GET /api/v1/attendance/punches?limit=50&cursor=eyJ0IjoiMjAyNi0xMS0yOFQwOTowMDowMFoiLCJpIjoiMDFhMi4uLiJ9
```

- The cursor is opaque: base64 of the last row's sort key.
- Sort on a stable, indexed key such as `(created_at, id)`, never on a timestamp alone.
- The response returns `meta.nextCursor`.

### 4.5 Rules

1. Never fetch unbounded result sets, in the API or in a job.
2. Never paginate only in React.
3. Never `SELECT *` on large tables. Select or project only the needed columns.
4. Index the commonly filtered and sorted columns. Composite indexes start with `tenant_id`.
5. Filter in the database, never in Java after loading.
6. Validate the page size and reject anything above the maximum.
7. Avoid an expensive `COUNT(*)` where it isn't needed.
8. Use keyset pagination for deep pages.
9. Records the user may not see must not appear in totals, counts or search results.

---

# 5. API Development Standards

All 40 modules follow one API design (ADR 0004).

### 5.1 REST conventions

```
/api/v1/{service-area}/{resource}          e.g. /api/v1/platform/tenants, /api/v1/org/departments
/api/v1/{service-area}/{resource}/{id}
/api/v1/{service-area}/{resource}/{id}/{sub-resource}     e.g. /tenants/{id}/status-history
POST /api/v1/{...}/{id}/actions/{verb}     e.g. /tenants/{id}/actions/suspend
```

- **Paths:** plural nouns, kebab-case, no verbs except under `/actions/`.
- **JSON:** camelCase.
- **IDs:** UUIDv7 strings (ADR 0007).
- **Version:** the major version in the path (`/v1`). Compatible changes (new optional fields) don't bump it. A breaking change means `/v2`, running alongside v1 for a deprecation period.

| Operation | Method | Success |
|---|---|---|
| Create | POST | 201 + body |
| List | GET | 200 + `data[]` + `meta` |
| Get by id | GET | 200 |
| Partial update | PATCH (send `version`) | 200 |
| Full replace (rare) | PUT | 200 |
| Delete (usually soft) | DELETE | 204 |
| Action / state change | POST `/actions/{verb}` | 200 or 202 |

### 5.2 Response standard (implemented)

Single item:

```json
{ "data": { "id": "01a220c3-f510-7523-9f06-dba9534598b5", "code": "umbrella-corp", "version": 1 }, "traceId": "…" }
```

Lists add `meta` (§4.1). Errors follow §2.3. **Services never hand-roll responses.** Use `ApiResponse.of(...)` and `ApiResponse.page(...)`.

### 5.3 API rules

- Use correct HTTP status codes (§2.1).
- Validate every request body and every path and query parameter (Bean Validation on request records, with messages a user can act on).
- **DTOs only:** request and response records, never JPA entities. Accept only the fields the operation allows, to prevent mass assignment.
- **Optimistic locking:** editable resources return `version`, PATCH must send it back, and a stale version returns 409 `VERSION_CONFLICT`.
- **Idempotency:** retry-sensitive POSTs (payments, payroll runs, imports) accept an `Idempotency-Key` header and return the original result on a retry.
- Apply request size limits, timeouts on outgoing calls, and rate limiting at the gateway.
- Document every endpoint with springdoc OpenAPI (`@Tag`, `@Operation(summary = "… (FRD id)")`).
- Return only the fields the screen needs, and avoid needless database calls.
- An id is never proof of access. Always check permission and tenant ownership.
- **Internal endpoints** (`/internal/**`) are never routed by the gateway. They are authenticated by service signatures, not user tokens.

### 5.4 API security

Authenticate every protected endpoint (the gateway and every service validate the JWT) and:
- check permissions with `@RequiresPermission`;
- check tenant ownership automatically through `common-tenant`, and explicitly in native SQL;
- check employee-level access (self, manager, HR scope);
- validate uploads, and prevent SQL injection (parameterised queries only), mass assignment and IDOR;
- apply rate limits, a CORS allowlist, HTTPS only, and security headers (set by the gateway).

---

# 6. Database Design & Transaction Standards

MySQL 8.4, **one database per service**: no service reads another's tables; it uses that service's API or events.

### 6.1 Table structure (template: `docs/design/table-template.sql`)

| Column | Purpose |
|---|---|
| `id BINARY(16)` | UUIDv7 primary key, generated in the application |
| `tenant_id BINARY(16)` | Tenant isolation (every tenant-owned table) |
| `created_at`, `created_by` | Creation time (UTC, `DATETIME(6)`) and actor |
| `updated_at`, `updated_by` | Last change and actor |
| `version BIGINT` | Optimistic locking |
| `deleted_at` | Soft delete, where the entity's lifecycle needs it |
| `valid_from`, `valid_to` | **Effective dating** for history-bearing data (org units, positions, salary; ADR 0005) |

Use the columns that fit the entity's lifecycle. Entities extend `TenantAuditedEntity` or `AuditedEntity`, which fill these columns automatically.

### 6.2 Database rules

1. Every table has a primary key. Tables use utf8mb4 with `utf8mb4_0900_ai_ci`.
2. Every schema change is a **Flyway migration** (`V<n>__description.sql`). Never edit a released migration and never change production by hand. Hibernate runs with `ddl-auto: validate`.
3. Define foreign keys within a service's own database. Across services, store the id only.
4. Index frequently filtered and sorted columns. Composite indexes follow real query patterns and start with `tenant_id`. Avoid duplicate indexes.
5. Use constraints for integrity: `NOT NULL`, `UNIQUE (tenant_id, code)`, and `CHECK` for enumerations.
6. Avoid N+1 queries: use fetch joins, batch fetching, or projections for lists.
7. Use the HikariCP pool, sized per service.
8. Pick types deliberately:
   - money is `DECIMAL(19,4)` plus a currency code, never float or double;
   - timestamps are `DATETIME(6)` in UTC;
   - calendar dates are `DATE`;
   - codes are `VARCHAR` with a CHECK constraint.
9. Store passwords and secrets only as hashes or encrypted values.
10. Avoid cascading deletes on business data. Prefer soft delete for critical records.
11. Use transactions for multi-step operations.

### 6.3 Transaction handling

- `@Transactional` sits on **application services**, not controllers or repositories. Read-only methods use `@Transactional(readOnly = true)`.
- An event is published **inside** the same transaction through the outbox, so a committed change always has its event and a rolled-back change never does.
- Side effects that can't be undone (emails, external calls, links) run **after commit**.

Example, a payroll batch:

```
for each batch of employees (e.g. 200):
    BEGIN
      load inputs → validate eligibility → calculate earnings and deductions
      save payroll rows + audit history + outbox event
    COMMIT   (on failure: ROLLBACK this batch, record the error, continue or stop per policy)
record run progress so the job can resume
```

Long-running work (payroll, imports) uses **controlled batches and resumable jobs**, never one transaction for the whole run.

### 6.4 Concurrency

- Optimistic locking (`version`) for user edits.
- `SELECT … FOR UPDATE` row locks, or `SKIP LOCKED` for work queues, where needed.
- Deadlock retry with bounded attempts.
- Unique constraints to stop duplicates.
- Idempotency keys, and duplicate-submission prevention in the UI.
- Isolation level appropriate to the operation (the MySQL default REPEATABLE READ unless reasoned otherwise).

Example: two HR administrators must never approve the same leave request twice. Use a state check plus `version`; the second attempt gets 409.

---

# 7. Monitoring & Observability Standards

**Mandatory in production.** Logging tells you what happened; monitoring tells you when something is going wrong.

```
HRMS applications (frontend · gateway · services · MySQL · jobs)
        → telemetry (logs · metrics · traces · events)
        → platform (dashboards · alerts · error tracking)
        → operations (detect · investigate · resolve)
```

### 7.1 Application

Every service exposes Spring Boot Actuator `health` (liveness and readiness), `info` and `prometheus`.

Monitor:
- request count, error rate (4xx and 5xx separately) and latency (p50, p95, p99) per endpoint;
- slow endpoints, throughput and concurrency;
- JVM memory, GC, threads and CPU;
- availability.

### 7.2 Database

Monitor:
- active connections and pool exhaustion (Hikari metrics);
- slow queries (MySQL slow log above a threshold), query time, deadlocks, lock waits;
- long-running transactions;
- CPU, memory and storage, and replication lag;
- failed connections.

### 7.3 Background jobs and events

Monitor:
- jobs pending, running, completed, failed and retried, and their duration;
- queue length and stuck jobs;
- **outbox backlog**: PENDING count and oldest age per handler;
- **DEAD events**: any is a warning, and any payroll-related one is critical.

### 7.4 Infrastructure

Monitor node and container health, CPU, memory and disk, network errors, container restarts, storage availability, backup status and certificate expiry.

### 7.5 Tools

| Tool | Purpose |
|---|---|
| **OpenTelemetry** (Java agent + browser SDK) | Traces, metrics and log correlation |
| **Prometheus** | Metrics collection and alert rules |
| **Grafana** | Dashboards (one template per service) |
| **Grafana Loki** | Central log aggregation |
| **Grafana Tempo** | Distributed traces |
| **Sentry** | Frontend and backend error tracking |

### 7.6 Initial alert thresholds

These are starting targets. Tune them against real traffic and SLOs.

| Metric | Alert when |
|---|---|
| API 5xx | Above 2% for 5 minutes |
| API latency | p95 above 1 s for 10 minutes |
| DB pool | Above 80% used |
| CPU / memory | Above 85% for 10 minutes |
| Disk | Above 80% |
| Outbox backlog | Oldest PENDING event older than 5 minutes |
| DEAD events | Any (critical if payroll or identity) |
| Failed jobs | Any critical payroll job failure |
| Availability | Below the agreed SLO |
| Backup | Any scheduled backup failure |

### 7.7 Distributed tracing

Every request is traceable across the gateway, services, database and event push, through one `traceId` (W3C `traceparent`).

```
Browser → Gateway (traceId 8ef9…) → core-hr-service → MySQL
                                  ↘ outbox → HTTP push → org-service → MySQL
```

---

# 8. Performance & Scalability Standards

Many organisations use the platform at once, so one heavy tenant must not slow the others down.

### 8.1 API performance

- Avoid needless calls; keep payloads small.
- Use virtual threads (enabled) for I/O-bound work.
- Set connect and read timeouts on every outgoing call.
- Optimise queries using `EXPLAIN` on new list queries.
- Rate-limit per user and per tenant.
- Cache reference data; use bulk operations where safe; avoid repeating calculations.

### 8.2 Caching

Cache:
- department, designation and location lists;
- organisation settings and permission metadata;
- **subscription entitlements**;
- holiday calendars and other reference data.

Rules:
- **Cache keys always include the tenant id.**
- Invalidate **immediately**, through an event, when permissions, entitlements or settings change.
- Use a local cache (Caffeine) or Redis (shared, in production).
- Don't cache sensitive employee or payroll data without a written security, isolation and invalidation design.

### 8.3 Background processing

| Operation | Approach |
|---|---|
| Bulk employee or attendance import | Background job with progress and an error report |
| Large export (e.g. 100k employees) | Background job, then a file link |
| Monthly payroll, payslip generation | Batched, resumable background job |
| Emails and notifications | Asynchronous through the notification service |
| Large reports, document conversion | Background job |

Use idempotent jobs, bounded retries with exponential backoff, a dead-letter state and job-status tracking (§14).

### 8.4 Performance testing

Scenarios: 100, 500 and 1,000 concurrent users; tenants with 10,000 and 100,000 employees; large attendance and payroll datasets; many tenants at the same time. Define target throughput and latency per critical workflow before release. These are test scenarios, not promised capacity. Tool: **k6** (or Gatling).

---

# 9. Security & Data Privacy Standards

**Critical for HRMS.** The product holds personal details, salaries, tax and bank data, and confidential company information.

### 9.1 Authentication (identity-service, ADR 0009)

- Passwords are hashed with **bcrypt** (a delegating encoder, so the algorithm can move to Argon2id later).
- Password policy: at least 10 characters with a letter and a digit, not the user's name or email, not a common password, and at most 72 bytes.
- Short-lived access tokens (15 minutes). Refresh-token rotation for confidential clients. Browser apps use authorization code + **PKCE**.
- **MFA (TOTP)** and **SSO** (Google, Microsoft) on the roadmap. After 5 failures the account locks for 15 minutes. Identical answers for unknown user and wrong password.
- One-time links (invite, reset) are single use and expire; only their hash is stored.
- Sessions are invalidated on logout. Secure cookie flags.

### 9.2 Authorisation

- Role-based access with **fine-grained permissions** (`module.feature.action`, catalog in `docs/architecture/permission-catalog.md`), checked on the server for every request.
- Attribute-based rules where needed: department, branch, manager→reportee, self-service limited to the employee's own records.
- **Module entitlement** (plan) is checked at the gateway and in services.
- Platform permissions (`platform.*`) are valid only for platform users.
- Hiding a button in the UI is never the security control.

### 9.3 Data security

- HTTPS everywhere, and encryption at rest (database, backups, object storage).
- **Field-level encryption** for the most sensitive values (bank account, PAN, Aadhaar).
- Private object storage with signed, short-lived URLs.
- Secrets live in a secrets manager, never in code or images.
- Mask data in the UI and in logs (show only the last 4 digits).
- Encrypted backups; retention and secure-deletion policies.

### 9.4 Personal-data protection (India DPDP Act 2023, and GDPR where applicable)

- **Classify data** as Public / Internal / Confidential / Restricted. Salary, bank, identity and health data are **Restricted**.
- **Collect the minimum** and record the purpose of each personal-data field.
- Support **access, correction and erasure requests** within the legal limits (payroll and statutory records have mandatory retention).
- **Consent and notice** where required (candidates, background verification).
- Report breaches through the incident process within the legal timelines.
- Never use real production personal data in development or test without approved anonymisation.

### 9.5 Security testing

Test for:
- SQL injection, XSS, CSRF;
- broken access control and IDOR, including insecure direct file access;
- mass assignment, JWT misuse (algorithm, issuer, expiry, audience);
- brute-force login and rate-limit bypass;
- **cross-tenant data leakage**;
- sensitive data exposure.

Use **OWASP ASVS** as the verification baseline and the **OWASP API Security Top 10** for API reviews.

---

# 10. Code Quality & Architecture Standards

### 10.1 Backend service structure

Every service has the same shape. Copy platform-service or identity-service.

```
backend/services/<name>-service/
 ├── pom.xml
 └── src/main/java/com/hrms/<name>/
      ├── <Name>ServiceApplication.java
      └── <context>/                    e.g. tenant/, plan/, account/, employee/
           ├── api/             REST controllers, request records, page controllers
           ├── application/     use-case services (@Transactional), views, ports, @ConfigurationProperties
           ├── domain/          entities, value objects, repositories, pure business rules
           └── infrastructure/  technical adapters: security config, event handlers, senders
    src/main/resources/  application.yml · db/migration/V<n>__*.sql · templates/ (identity only)
    src/test/java/       unit · integration · ArchitectureTest
```

**Layer rules** (enforced by ArchUnit; a violation fails the build):
- `api` → `application` → `domain`; `api` must not use `domain` directly.
- `infrastructure` is used by nobody but Spring.
- Constructor injection only.
- No `System.out`, no java.util.logging.
- Tenant-safe data access (§18).

### 10.2 Frontend structure

```
frontend/src/
 ├── app/          providers, theme, router, shell (layout + navigation)
 ├── shared/       api/ (one API client), auth/, ui/ (PageHeader, states, …), hooks/
 ├── features/<module>/   api.ts (types + calls), pages, dialogs, pure logic, tests
 ├── pages/        app-level pages (home, sign-in, not found)
 └── test/         test setup and helpers
```

### 10.3 Naming conventions

| Item | Convention | Example |
|---|---|---|
| Java packages | lower-case, by bounded context | `com.hrms.corehr.employee.application` |
| Java classes | PascalCase nouns; services `XxxService`, controllers `XxxController`, repositories `XxxRepository` | `TenantService` |
| Java methods and fields | camelCase verbs and nouns | `registerTenant`, `primaryAdmin` |
| Constants and error codes | UPPER_SNAKE_CASE | `TENANT_CODE_TAKEN` |
| REST paths | plural, kebab-case | `/api/v1/org/cost-centers` |
| JSON fields | camelCase | `totalElements` |
| DB tables and columns | snake_case, singular table names | `user_invitation.token_hash` |
| Migrations | `V<n>__<what>.sql` | `V5__user_invitation.sql` |
| Events | `<service>.<aggregate>.<event>.v<n>` | `platform.tenant.created.v1` |
| Permissions | `<module>.<feature>.<action>` | `corehr.employee.view` |
| React components | PascalCase file and name | `TenantDetailPage.tsx` |
| TS functions, hooks and variables | camelCase; hooks start with `use` | `useApiQuery` |
| Tests | `*Test.java`, `*IntegrationTest.java`, `*.test.ts(x)` | `TenantApiTest` |

### 10.4 Code quality rules

1. Format automatically: **Spotless with Palantir Java Format** for Java, **Prettier** for TS/CSS.
2. Use meaningful names: no abbreviations, no `data2`.
3. Keep methods small and focused, with one reason to change.
4. No duplicate code. Shared concerns go into `platform-libs` or `frontend/src/shared`.
5. Apply SOLID where it helps, and avoid speculative abstraction.
6. Keep business logic out of controllers, and queries out of business rules.
7. Use constructor injection and `@ConfigurationProperties` records. Nothing hard-coded: every external value is `${ENV:default}`.
8. Use strict types: Java records and enums, and TypeScript `strict` mode. No `any` without a comment saying why.
9. Javadoc and TSDoc **explain why** for important business rules; code says what.
10. Leave no unused code, imports or commented-out blocks.
11. No circular dependencies between packages or modules.
12. Keep secrets outside source control (`.env`, keys and `.tools/` are git-ignored).
13. Static analysis and linting must pass: Checkstyle, ArchUnit, ESLint, TypeScript.
14. Every change is reviewed against §20 before merge.
15. Never suppress an exception or a lint rule without a written reason.

---

# 11. Testing Standards

Every module has an appropriate testing strategy **before** production deployment.

### 11.1 Testing types

| Type | What it validates | Where |
|---|---|---|
| Unit | Business rules and pure logic | JUnit 5 / Vitest |
| Integration | Database, repositories, transactions, events, on **real MySQL** | `@HrmsIntegrationTest` |
| API | Request, response, status codes, error codes, permissions | MockMvc |
| Architecture | Layering, tenant safety, banned APIs | ArchUnit (`HrmsArchitectureRules`) |
| Component (UI) | Screens with a fake backend | Vitest + Testing Library |
| End-to-end | Complete workflows in a real browser | **Playwright** |
| Regression | Previously working features | The whole suite in CI |
| Security | Authentication, authorisation, tenant isolation, OWASP | Tests + OWASP ZAP |
| Performance, load, stress | Latency, throughput, limits | k6 / Gatling |
| Compatibility | Supported browsers and screen sizes (desktop, tablet, 390 px phone) | Playwright |
| Accessibility | Keyboard, screen-reader, contrast (WCAG 2.1 AA) | axe + manual checks |

### 11.2 Tools

| Area | Tools |
|---|---|
| Backend | JUnit 5, AssertJ, Spring Boot Test / MockMvc, Testcontainers or local MySQL, ArchUnit |
| Frontend | Vitest, Testing Library, Playwright |
| Load | k6 (or Gatling) |
| API exploration | Postman (optional) |
| Security | OWASP ZAP, dependency scanning |

### 11.3 Mandatory test scenarios for every API

1. Valid request.
2. Invalid request.
3. Missing required fields.
4. Invalid data types and formats.
5. Unauthenticated (401).
6. Missing permission (403).
7. **Cross-tenant access (404, data never leaks).**
8. Duplicates (409).
9. Not found.
10. Database failure handling.
11. Concurrent updates (409 on a stale version).
12. Large data volumes and paging limits.
13. Empty result sets.
14. Boundary values.
15. Unexpected exceptions mapped to 500 with no internal detail.

**Every UI screen** also checks: loading, empty and error states; validation messages; server errors shown on the right field; no double submit; permission-based actions; and a phone layout.

### 11.4 Coverage gates

| Area | Target |
|---|---|
| Critical business logic | 90%+ |
| Overall backend | 80%+ |
| Critical API workflows | 100% have integration tests |
| Authorisation and tenant-isolation paths | 100% of defined scenarios |
| Payroll calculation rules | 100% of defined rules, with worked examples |

Coverage alone does not prove quality. Test real business scenarios with meaningful assertions.

---

# 12. Frontend Development Standards

### 12.1 API integration

- **One API client** (`src/shared/api/client.ts`) for every call. It handles auth headers, the expired-session flow, timeouts, cancellation and duplicate-request sharing, turns failures into a typed `ApiError` (kind, code, field details, traceId), and handles network failures.
- Handle 401, 403, 404, 409, 422, 429 and 5xx distinctly.
- Each module keeps its API types and calls in `features/<module>/api.ts`.
- Tokens stay **in memory**, never in localStorage.

### 12.2 Loading and UI states

Every API-driven screen supports:
- initial and table loading (skeletons) and pagination loading;
- an empty state with a next action;
- an error state with **retry** and the trace reference;
- success notification, partial data, and export progress.

**A loader must never run forever.**

### 12.3 Forms

- Required, type, date, number and file validation, **mirroring the backend rules from one shared module**.
- Field-level messages, with **server errors mapped to the exact field**.
- Duplicate-submission prevention; unsaved-changes warning; clear and reset.
- Ant Design `Form` with `noValidate`, so browser-native checks never silently block a submit.

### 12.4 Tables

Every data table:
- pages, filters, sorts and searches **on the server** (§4);
- has numbered pagination, rows per page, jump-to-page and an "x–y of N" total;
- keeps its state in the URL, debounces search, and lets the user choose visible columns;
- is responsive (fewer columns on phones);
- has empty and loading states, export, and permission-based row actions.

### 12.5 UI system, accessibility and language

- **Ant Design 6** for every component, with the shared HRMS theme (light and dark) and shared page header, states and status tags. No hand-rolled tables, dialogs or pagination.
- **Accessibility:** WCAG 2.1 AA. Labelled inputs, keyboard access, visible focus, sufficient contrast, status never shown by colour alone.
- **Internationalisation:** all user-facing text goes through i18n (planned). Dates, numbers and currency are formatted for the user's locale (en-IN / en-GB first).

### 12.6 Frontend performance

- Lazy-load module routes and split large bundles.
- Avoid unnecessary re-renders; virtualise very large lists.
- Optimise images; debounce search; cancel outdated requests.
- Keep global state minimal and cache carefully.
- Never keep sensitive employee data in browser storage.

---

# 13. File & Document Management Standards

Employee documents, resumes, payslips and tax forms are among the most sensitive data in the product.

### 13.1 Upload

1. Validate the extension **and** the real content type (magic bytes).
2. Enforce size limits per document type (413 when exceeded).
3. Store under generated, unique names, never the user's file name.
4. Block executables and scripts, and **scan for malware** before the file becomes available.
5. Restrict access by tenant and permission. Keys include the tenant: `tenants/{tenantId}/…`.
6. Use **private** object storage only.
7. Record metadata and audit history (who uploaded, when, size, type).

### 13.2 Download

- Check authorisation and tenant before every download.
- No public URLs. Use **signed URLs that expire within minutes**.
- Stream large files; set correct `Content-Type` and `Content-Disposition`.
- Log downloads of sensitive documents (audit), and prevent path traversal.

### 13.3 Large files

Never read a whole large file into memory. Use streaming and multipart uploads straight to object storage (signed upload URLs), background processing (conversion, thumbnails, scanning), and streaming downloads.

---

# 14. Background Job & Event Standards

### 14.1 Job categories

| Job | Strategy |
|---|---|
| Payroll processing | Controlled, resumable batches |
| Employee / attendance import | Background worker with validation report |
| Payslip generation | Background worker |
| Email and notification delivery | Notification service, asynchronous |
| Report generation, document processing | Background worker |
| Subscription reminders, data retention, backups | Scheduled jobs |

### 14.2 Mandatory job standards

Every job has:
- a unique job id, status tracking, and progress for long jobs;
- retries with **exponential backoff** and a maximum attempt count;
- **idempotency**: re-running never double-processes;
- timeouts, failure logging and a dead-letter state;
- safe cancellation, duplicate-run prevention (a lock per scope and period), and worker health monitoring;
- a tenant context.

Scheduled jobs in multi-instance services must hold a lock (a database lease, or ShedLock) so only one instance runs each job.

Job lifecycle:

```
PENDING → QUEUED → PROCESSING → COMPLETED
                        │
                        └─ failure → RETRY (bounded, backoff) → … → DEAD → manual investigation
```

### 14.3 Events (ADR 0003, implemented in `common-events`)

- Publish domain events through the **transactional outbox**: `EventPublisher.publish(type, subject, data)` inside the business transaction.
- Event type: `<service>.<aggregate>.<event>.v<n>`. Adding fields is compatible. A breaking change means a new `.v2`.
- **Handlers are idempotent.** They are delivered at least once, with exactly-once *effect* per handler through the processed-event record. Write handlers as "ensure", never blind inserts.
- **Cross-service delivery** is a signed HTTP push to `/internal/events` (HMAC, timestamp window). Each subscriber is its own outbox handler with retries and a DEAD state.
- Failed events go to `DEAD` after the retry limit. They are monitored (§7.3) and can be re-queued after the fix.
- Events never contain secrets, and carry only the personal data the consumer genuinely needs.

---

# 15. Data Integrity, Audit & Business Rule Standards

Every important change must be traceable.

### 15.1 Audit history (`common-audit`)

Record:
- who (user or service), what operation, which record, when;
- which tenant;
- previous and new values where appropriate. Fields marked `@Sensitive` are recorded as changed but without their values.
- the trace and correlation id;
- the source (UI, API, integration, job).

Audit events go through the outbox to the audit-service (append-only, partitioned by month). Protect audit records from modification and deletion.

### 15.2 Data integrity

- Use unique and foreign-key constraints; **validate business rules on the backend**.
- Prevent duplicate employees, duplicate payroll runs, invalid leave balances and unauthorised salary changes.
- Keep salary, department and position history through effective dating; never overwrite history.
- Soft-delete critical business records, never hard-delete them.
- Reconcile payroll and financial records (totals, bank file against payroll register).

### 15.3 Business rule examples

| Module | Rule (enforced in the domain or application layer, with a 422 code) |
|---|---|
| Platform | A tenant code is unique and permanent; status changes follow the allowed transitions only |
| Employee | Joining date must satisfy the configured employment rules; employee code unique per tenant |
| Attendance | Duplicate punches are detected and handled, not double-counted |
| Leave | Cannot approve beyond the available balance where policy forbids it; cannot approve your own request |
| Payroll | No duplicate run for the same scope and period; a locked period cannot change |
| Expense | A settled claim cannot be reimbursed again |
| Asset | Cannot assign an asset that is unavailable |
| Recruitment | Candidate status changes follow the defined pipeline only |
| Exit | No final settlement before mandatory clearances are complete |

---

# 16. Deployment, CI/CD & Environment Standards

### 16.1 Environments

```
Local (developer) → Development → QA / Testing → Staging / UAT → Production
```

Each environment has its own databases, credentials, API endpoints, storage, secrets, monitoring and access rights. **Never use real production personal or payroll data outside production** without approved anonymisation.

### 16.2 CI/CD pipeline (GitHub Actions + Argo CD)

```
push / pull request
 → format check (Spotless, Prettier) → lint & static analysis (Checkstyle, ArchUnit, ESLint, tsc)
 → unit + integration + component tests → dependency & security scan
 → build images (tagged with the commit) → deploy to Development automatically
 → promote to Staging → UAT + end-to-end tests → approval
 → Production (rolling) → health checks, smoke tests, monitoring watch
```

### 16.3 Deployment rules

- Docker images: one per service, built once and promoted unchanged through the environments.
- Environment-specific configuration through environment variables and Helm values. Secrets come from the secrets manager.
- Flyway migrations run before the new version takes traffic. They must be **backward compatible** with the previous release (expand, then contract), so rollback stays possible.
- Liveness and readiness probes on Actuator health.
- Rolling or controlled deployments, with the ability to roll back to the previous image.
- Verify critical APIs after deploying, watch errors after the release, and keep a deployment history.
- Infrastructure is code (Terraform). There are no manual production changes.

---

# 17. Backup & Disaster Recovery Standards

Backups are not optional for an HRMS.

| Standard | Requirement |
|---|---|
| Database backup | Automated, scheduled, per service database |
| Point-in-time recovery | Enabled (binary logs / managed service PITR) |
| Encryption | Mandatory for all backups |
| Retention | Per business and legal policy (statutory payroll retention applies) |
| File storage | Versioning and recovery for object storage |
| Restore testing | Scheduled and documented (at least quarterly) |
| Disaster recovery | Documented, rehearsed procedure |
| Objectives | Defined RPO and RTO |
| Monitoring | Alert on any backup failure |
| Access | Restricted and audited |

Starting targets for a business-critical HRMS: **RPO ≤ 15 minutes, RTO ≤ 4 hours**. Confirm them against infrastructure and business needs.

---

# 18. Multi-Tenant SaaS Standards

One of the most important areas: many organisations share one platform.

### 18.1 Mandatory tenant isolation rules

1. Every tenant-owned record carries `tenant_id` (ADR 0001: shared schema).
2. Tenant identity comes **only** from the authenticated token (`TenantContext`), never from a client-supplied field.
3. Every query is tenant-filtered automatically (Hibernate `@TenantId`). The **statement guard** rejects unscoped SQL. Native queries must include `tenant_id`, or be explicitly reviewed (`@TenantSafeNativeQuery(reason)`).
4. Check tenant ownership before any update, delete or document access. Another tenant's record is answered with **404**.
5. No cross-tenant reports, exports or search.
6. Cache keys include the tenant.
7. Background jobs and events carry and restore the tenant context.
8. Integrations and webhooks validate the tenant context.
9. Tenant configuration changes are audited.
10. **Every sensitive API has a cross-tenant test.**
11. Plan entitlements: a module not in the tenant's plan is hidden in the UI and returns 403 `MODULE_NOT_ENTITLED` from the API.
12. Tenant lifecycle: suspended or closed tenants' users cannot sign in; read-only tenants cannot write.

```
Tenant A (Organisation A): employees · attendance · payroll · documents
Tenant B (Organisation B): employees · attendance · payroll · documents
          ── strict isolation: neither can see or infer the other's data ──
```

---

# 19. Engineering Tools

| Area | Tool |
|---|---|
| Backend language / framework | Java 21, Spring Boot 3.5, Spring Cloud Gateway |
| Build | Maven (wrapper) |
| Authentication | Spring Authorization Server (OAuth 2.1 / OIDC, JWT, PKCE) |
| Database / migrations / ORM | MySQL 8.4 / Flyway / Hibernate 6 (JPA) |
| Validation | Jakarta Bean Validation |
| API docs | springdoc-openapi (OpenAPI 3) |
| Mapping | Java records, MapStruct where useful |
| Frontend | React 18, TypeScript, Vite, Ant Design 6, react-router |
| Backend tests | JUnit 5, AssertJ, MockMvc, Testcontainers / local MySQL, ArchUnit |
| Frontend tests | Vitest, Testing Library |
| End-to-end tests | Playwright |
| Load tests | k6 (or Gatling) |
| Formatting / linting | Spotless (Palantir Java Format), Checkstyle; Prettier, ESLint, TypeScript strict |
| Coverage | JaCoCo |
| Code quality dashboard | SonarQube (optional) |
| Security scanning | OWASP ZAP, OWASP Dependency-Check or GitHub Dependabot |
| Logging | SLF4J + Logback (JSON in shared environments) |
| Metrics / dashboards | Micrometer + Prometheus / Grafana |
| Logs / traces | Grafana Loki / OpenTelemetry + Grafana Tempo |
| Error tracking | Sentry |
| CI/CD | GitHub Actions, Docker, Helm, Argo CD, Terraform |
| Object storage | S3 (SeaweedFS locally) |

---

# 20. Mandatory Pull-Request Checklist

Every pull request, in every module, is checked against this list before merge.

**1. Exception handling**
- [ ] Uses the central handler; correct HTTP status codes and stable error codes
- [ ] Business exceptions handled; no raw exception or SQL details exposed
- [ ] Transactions roll back correctly; external failures handled with timeouts

**2. Logging**
- [ ] Structured logging with traceId and correlationId; tenant and user context via MDC
- [ ] Correct levels; sensitive data never logged; each exception logged once

**3. API & pagination**
- [ ] Follows ADR 0004 (URLs, camelCase, `data/meta/traceId`, error contract)
- [ ] Lists page on the server, with size limits, whitelisted sort and filter, and a stable sort
- [ ] Only needed fields returned; request validated; permission checked; OpenAPI documented

**4. Database**
- [ ] Flyway migration provided (backward compatible); indexes for new queries; constraints applied
- [ ] No N+1; transactions on application services; optimistic locking on editable data
- [ ] Events published through the outbox inside the transaction

**5. Security & privacy**
- [ ] Authentication and permission checks; **tenant isolation verified**; module entitlement respected
- [ ] Input validated; files secured; sensitive fields protected and masked; no secrets in code

**6. Performance**
- [ ] No unbounded loading or needless calls; large work moved to background jobs
- [ ] Timeouts set; tenant-aware caching with invalidation; tested with realistic volumes

**7. Testing & quality**
- [ ] Unit, integration and API tests, including the §11.3 scenarios (negative, 403, **cross-tenant**, concurrency)
- [ ] UI: component tests plus end-to-end in a real browser (Playwright); loading, empty and error states checked
- [ ] Format, lint, ArchUnit, Checkstyle and type checks pass; reviewed by another developer

**8. Frontend (if UI changed)**
- [ ] Ant Design components and the shared theme; server-side table features; forms with field errors and no double submit
- [ ] Accessible (labels, keyboard, contrast); phone layout and dark mode checked

**9. Monitoring & deployment**
- [ ] Metrics and health exposed; errors observable; jobs and outbox monitored
- [ ] Configuration through environment variables; rollback plan (backward-compatible migration)

---

# 21. Governance, Definition of Done & Non-Negotiable Standards

### 21.1 Where the standards live (this repository)

```
coding strands.md              this document (rules)
docs/adr/                      architecture decisions (detailed source of truth)
docs/frd/                      functional requirements per module
docs/architecture/             domain model, permission catalog
docs/design/                   table template, schema designs
docs/qa/test-strategy.md       test strategy
docs/sprint-plan.md            delivery plan (40 sprints)
docs/HANDOFF.md                project state and developer guide
backend/config/checkstyle/     enforced Java style
.github/workflows/ci.yml       enforced pipeline
```

Standards are **enforced by tooling**: build checks, ArchUnit, CI and the checklist above. Changes to a standard go through an ADR or a reviewed edit of this document.

### 21.2 Definition of done (every story)

1. The FRD and acceptance criteria are met; permissions and tenant isolation are respected.
2. Backend: `mvnw verify` is green (tests, ArchUnit, Checkstyle, Spotless).
3. Frontend: tests, type check, lint, format and build are green, with no console warnings.
4. Every new function is verified end to end in a real browser (desktop, phone, dark mode).
5. Documentation is updated (ADR, FRD notes, permission catalog, README) where behaviour changed.
6. The pull-request checklist (§20) is complete and reviewed.

### 21.3 Non-negotiable standards

1. Every API uses centralised exception handling and the standard error contract.
2. Every API follows the standard response contract (ADR 0004).
3. Every list API uses server-side pagination with enforced limits.
4. Every tenant-owned operation enforces tenant isolation, and is tested for it.
5. Every critical business operation has audit history.
6. Every production service has structured logging, metrics, tracing and alerts.
7. Every database change is a reviewed, backward-compatible migration; integrity is protected by constraints.
8. Every long-running task runs as an idempotent background job.
9. Every module has unit, integration and end-to-end tests.
10. Every release passes security, quality and deployment checks.
11. Sensitive personal data is never logged, exposed or stored unprotected.
12. Every user-facing screen has loading, empty and error states, and works on phone and desktop.
