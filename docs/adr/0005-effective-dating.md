# ADR 0005 — Effective-dated records

**Status:** Proposed · **Date:** 2026-11-27

## Context
HR data changes over time and is often entered in advance or retroactively: a promotion effective next month, a salary revision back-dated to April, a reorg on July 1. Payroll arrears, org charts "as of" a date and audit all need the full timeline.

## Decision
Use **valid-time tables** for: org units, positions, employment (job/department/manager/location/grade), employee salary, cost-center assignment, statutory rule sets, and leave policy assignments.

```sql
CREATE TABLE employment (
  id            uuid PRIMARY KEY,
  tenant_id     uuid NOT NULL,
  employee_id   uuid NOT NULL,
  valid_from    date NOT NULL,
  valid_to      date NOT NULL DEFAULT 'infinity',   -- exclusive
  department_id uuid NOT NULL,
  manager_id    uuid,
  ...
  change_reason varchar(40) NOT NULL,                -- HIRE, TRANSFER, PROMOTION, CORRECTION…
  EXCLUDE USING gist (tenant_id WITH =, employee_id WITH =, daterange(valid_from, valid_to) WITH &&)
);
```
- Ranges are **half-open** `[valid_from, valid_to)`; the open-ended current row has `valid_to = 'infinity'`.
- The `EXCLUDE` constraint (needs `btree_gist`) makes overlapping periods impossible.
- Inserting a new period **splits** the current one (close at the new `valid_from`). Done only through a domain service, never ad-hoc SQL.
- Corrections (fixing a wrong value in a past period) are distinguished from changes via `change_reason = CORRECTION` and are audited.
- Reads default to "today"; APIs accept `asOf`.
- Events carry `effectiveDate`, so consumers (payroll) know when a change applies.

## Consequences
- ✅ Future-dated changes, history and retro payroll fall out naturally.
- ⚠️ Queries are more complex; a shared `EffectiveDatedRepository` helper is provided in Sprint 4.
