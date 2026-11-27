# ADR 0007 — Identifiers

**Status:** Proposed · **Date:** 2026-11-27

## Decision
- **Technical IDs:** UUIDv7 (time-ordered, index-friendly, safe to generate in any service, no cross-tenant guessing). Stored as MySQL `BINARY(16)` (`UUID_TO_BIN`/`BIN_TO_UUID` for manual queries). Generated in the application.
- **Business codes:** human-readable, per tenant, from config-service number sequences: `EMP-2026-00042`, `POS-ENG-0007`, `REQ-000123`. Unique per `(tenant_id, code)`; format configurable by the tenant.
- APIs expose the UUID as `id` and the business code as `code`/`employeeNumber`. URLs use UUIDs.
- Never expose database sequences or row counts in IDs.

## Consequences
- ✅ No coordination needed between services to create IDs.
- ⚠️ Tenants who import from another HRMS can keep their old employee numbers (import maps them to `employeeNumber`).
