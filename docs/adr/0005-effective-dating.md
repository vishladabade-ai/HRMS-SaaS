# ADR 0005 — Effective-dated records

**Status:** Proposed · **Date:** 2026-11-27 · **Revised:** 2026-11-27 (MySQL)

## Context
HR data changes over time and is often entered in advance or retroactively: a promotion effective next month, a salary revision back-dated to April, a reorg on July 1. Payroll arrears, org charts "as of" a date and audit all need the full timeline.

## Decision
Use **valid-time tables** for: org units, positions, employment (job/department/manager/location/grade), employee salary, cost-center assignment, statutory rule sets, and leave policy assignments.

```sql
CREATE TABLE employment (
  tenant_id     BINARY(16)  NOT NULL,
  id            BINARY(16)  NOT NULL,
  employee_id   BINARY(16)  NOT NULL,
  valid_from    DATE        NOT NULL,
  valid_to      DATE        NOT NULL DEFAULT '9999-12-31',  -- exclusive; open-ended = 9999-12-31
  department_id BINARY(16)  NOT NULL,
  manager_id    BINARY(16)  NULL,
  -- ...
  change_reason VARCHAR(40) NOT NULL,                       -- HIRE, TRANSFER, PROMOTION, CORRECTION…
  PRIMARY KEY (tenant_id, id),
  UNIQUE KEY ux_employment_start (tenant_id, employee_id, valid_from),
  KEY ix_employment_asof (tenant_id, employee_id, valid_from, valid_to),
  CONSTRAINT ck_employment_range CHECK (valid_to > valid_from)
);
```

- Ranges are **half-open** `[valid_from, valid_to)`; the current open-ended row has `valid_to = '9999-12-31'`.
- **No-overlap rule:** MySQL has no exclusion constraints, so overlap is prevented by:
  1. the shared `EffectiveDatedRepository` (Sprint 4), which inside one transaction locks the employee's periods (`SELECT … FOR UPDATE` on `(tenant_id, employee_id)`), closes the current period and inserts the new one;
  2. `UNIQUE (tenant_id, employee_id, valid_from)` against duplicate starts;
  3. a nightly integrity job that reports any overlapping periods (should always be zero).
- Writes go only through the domain service, never ad-hoc SQL.
- Corrections (fixing a wrong value in a past period) use `change_reason = CORRECTION` and are audited.
- "As of" query: `WHERE tenant_id = ? AND employee_id = ? AND valid_from <= :asOf AND valid_to > :asOf`.
- Reads default to today; APIs accept `asOf`. Events carry `effectiveDate`.

## Consequences
- ✅ Future-dated changes, history and retro payroll fall out naturally.
- ⚠️ Overlap protection lives in the application; the repository helper and integrity job are mandatory.
