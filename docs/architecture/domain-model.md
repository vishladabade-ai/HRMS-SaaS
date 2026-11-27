# Shared Domain Model

The core entities every module depends on. Each entity has exactly **one owning service**; other services hold read copies via events.

## Entity map

```
                         ┌──────────────┐
                         │    Tenant    │  platform-service
                         └──────┬───────┘
                                │ 1..*
                         ┌──────▼───────┐
                         │ LegalEntity  │  organization-service
                         └──────┬───────┘
              ┌─────────────────┼──────────────────┐
        ┌─────▼─────┐     ┌─────▼─────┐      ┌─────▼──────┐
        │  Branch / │     │  OrgUnit  │◄─┐   │ CostCenter │
        │ Location  │     │ (tree,    │  │   └────────────┘
        └───────────┘     │ eff-dated)│──┘ parent
                          └─────┬─────┘
                                │ 1..*
                          ┌─────▼─────┐        ┌─────────────┐
                          │ Position  │───────►│ Designation │
                          │(eff-dated)│        │ / Grade     │
                          └─────┬─────┘        └─────────────┘
                                │ 0..1 holder (per period)
┌──────────┐  1..*  ┌───────────▼──────────┐
│ Employee │───────►│      Employment      │  core-hr-service
│ (person) │        │ (eff-dated: dept,    │
└────┬─────┘        │ position, manager,   │
     │              │ location, grade,     │
     │              │ type, cost center)   │
     │              └──────────────────────┘
     │ 0..1
┌────▼─────┐
│ UserAcct │  identity-service (Keycloak user + roles)
└──────────┘
```

## Entities

| Entity | Owner | Key attributes | Notes |
|---|---|---|---|
| **Tenant** | platform | id, code, name, status, plan, region, createdAt | Root of isolation. Status: `TRIAL, ACTIVE, GRACE, READ_ONLY, SUSPENDED, CLOSED` |
| **LegalEntity** | organization | id, name, registration numbers (CIN, PAN, TAN, PF/ESI codes), country, state, address | Payroll & statutory are per legal entity |
| **Branch / Location** | organization | id, legalEntityId, name, address, geo (lat/long, radius), timezone, holiday calendar | Drives holidays, PT state, geofence |
| **OrgUnit** | organization | id, code, name, type (DIVISION, DEPARTMENT, SUB_DEPARTMENT, TEAM, BUSINESS_UNIT), parentId, headPositionId, validFrom/To | Tree; effective-dated |
| **CostCenter** | organization | id, code, name, legalEntityId | |
| **Designation** | organization | id, code, title, jobFamily | "Senior Engineer" |
| **Grade** | organization | id, code, rank, salary band reference | "G5" |
| **EmploymentType** | organization | id, code (PERMANENT, CONTRACT, INTERN, CONSULTANT…) | Configurable |
| **Position** | organization | id, code, orgUnitId, designationId, gradeId, locationId, parentPositionId, budgetedFte, status (OPEN, FILLED, FROZEN, CLOSED), validFrom/To | Approved headcount lives here, independent of people |
| **Employee** | core-hr | id, employeeNumber, legal name, preferred name, DOB, gender, personal/work email, phone, nationality, identity numbers (encrypted), status, subStatus | The person. Never deleted, only separated |
| **Employment** | core-hr | id, employeeId, validFrom/To, legalEntityId, orgUnitId, positionId, designationId, gradeId, managerId, locationId, employmentTypeId, costCenterId, changeReason | The job, over time (ADR 0005) |
| **UserAccount** | identity | id (= Keycloak user id), tenantId, employeeId?, email, status, roles | Not every user is an employee (platform staff, auditors); not every employee has login (some factory workers) |

## Employee status model

| Status | Sub-status | Meaning |
|---|---|---|
| `PRE_JOINING` | `OFFER_ACCEPTED`, `DOCS_PENDING`, `READY` | Exists before joining date |
| `ACTIVE` | `PROBATION`, `CONFIRMED`, `NOTICE_PERIOD`, `SUSPENDED` | Working (or on paid suspension) |
| `SEPARATED` | `RESIGNED`, `TERMINATED`, `RETIRED`, `ABSCONDED`, `DECEASED`, `CONTRACT_ENDED` | Left the company |
| `INACTIVE` | `NO_SHOW`, `OFFER_REVOKED` | Never joined / record closed |

"On leave" is **not** an employment status: it comes from time-service for a date.

Allowed transitions (enforced in core-hr domain):
```
PRE_JOINING → ACTIVE(PROBATION|CONFIRMED) | INACTIVE
ACTIVE(PROBATION) → ACTIVE(CONFIRMED) | ACTIVE(NOTICE_PERIOD) | SEPARATED
ACTIVE(CONFIRMED) ↔ ACTIVE(SUSPENDED)
ACTIVE(*) → ACTIVE(NOTICE_PERIOD) → SEPARATED | back to previous (withdrawal)
SEPARATED → (rehire creates a new Employment period; same Employee)
```

## Relationship rules
- An employee has **exactly one primary Employment period** per date (no overlaps, ADR 0005). Concurrent secondary assignments (matrix reporting) are a later extension.
- `managerId` points to an **Employee**, resolved at a date. If empty, the manager is derived from the org unit's head position holder.
- A Position has at most `budgetedFte` holders at a date.
- Department Head, Manager and Team Lead are **relationships**, not roles: permissions such as "approve leave for my reports" are evaluated from Employment data (ABAC), not assigned manually.

## Common fields (all tenant-owned tables)
`tenant_id BINARY(16)`, `id BINARY(16)` (primary key `(tenant_id, id)`), `created_at DATETIME(6)` (UTC), `created_by BINARY(16)`, `updated_at`, `updated_by`, `version BIGINT`, `deleted_at DATETIME(6) NULL`.
