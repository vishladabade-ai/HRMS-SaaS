# ADR 0004 — REST API standard

**Status:** Proposed · **Date:** 2026-11-27

## Decision

**URLs**
- `/api/v1/{service-area}/{resource}` via the gateway, e.g. `/api/v1/org/departments`, `/api/v1/employees/{id}/employments`.
- Plural nouns, kebab-case, no verbs except for actions: `POST /api/v1/employees/{id}/actions/confirm`.
- Major version in path; non-breaking changes do not bump it.

**Success response**
```json
{
  "data": { … } | [ … ],
  "meta": { "page": 0, "size": 20, "totalElements": 135, "totalPages": 7 },
  "traceId": "4bf92f3577b34da6"
}
```
`meta` only for lists.

**Error response** (also used for 4xx/5xx from the gateway)
```json
{
  "error": {
    "code": "EMPLOYEE_NOT_FOUND",
    "message": "Employee not found",
    "details": [ { "field": "email", "code": "INVALID_FORMAT", "message": "must be a valid email" } ]
  },
  "traceId": "4bf92f3577b34da6"
}
```
| Status | When |
|---|---|
| 400 | Validation failed (`VALIDATION_FAILED`, with `details`) |
| 401 | Missing/invalid token |
| 403 | No permission (`PERMISSION_DENIED`) or module not in plan (`MODULE_NOT_ENTITLED`) |
| 404 | Not found (also returned for other tenants' records: never reveal existence) |
| 409 | Conflict: optimistic lock (`VERSION_CONFLICT`), duplicate (`DUPLICATE`), invalid state transition |
| 422 | Business rule violated (`LEAVE_BALANCE_INSUFFICIENT`) |
| 429 | Rate limited |

**Lists:** `?page=0&size=20&sort=lastName,asc&sort=joinDate,desc&filter=status:eq:ACTIVE&filter=joinDate:gte:2026-01-01&q=free text`
Operators: `eq, ne, gt, gte, lt, lte, in, like, between, null`. Max `size` = 200. Only whitelisted fields are filterable/sortable.

**Effective-dated reads:** `?asOf=2026-04-01` (default today).

**Concurrency:** responses include `version`; updates send it back (`If-Match` header or body field); mismatch → 409.

**Idempotency:** `POST` that creates money/payroll/approval side effects accept `Idempotency-Key` header.

**Dates:** ISO-8601; instants in UTC (`2026-11-27T10:15:00Z`), business dates as `LocalDate` (`2026-11-27`). Money: `{ "amount": "12500.00", "currency": "INR" }` (string amount, never float).

**Docs:** springdoc OpenAPI at `/v3/api-docs`; the frontend client is generated from it.

## Consequences
- ✅ One frontend data layer works for every module.
- ⚠️ Implemented once in `common-web` (Sprint 2); services must not hand-roll responses.
