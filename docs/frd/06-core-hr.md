# FRD 06 — Core HR & Employee Management

**Owner service:** core-hr-service · **Build:** Sprint 5 (master), Sprint 6 (lifecycle, bulk)

## 1. Purpose
Single source of truth for employees and their employment history. Every other module reads employees from here (via API or events).

## 2. Functional requirements

### 2.1 Employee master (S5)
| ID | Requirement |
|---|---|
| CHR-001 | Personal: legal first/middle/last name, preferred name, DOB, gender (configurable list incl. "prefer not to say"), marital status, nationality, blood group, photo. |
| CHR-002 | Contact: work email (unique per tenant), personal email, mobile (E.164), current & permanent address. |
| CHR-003 | Family & dependents: name, relation, DOB, is-nominee, is-dependent (used by benefits later). |
| CHR-004 | Emergency contacts: at least 1 required before activation (configurable). |
| CHR-005 | Education: qualification, institution, specialization, year, grade; documents attached. |
| CHR-006 | Previous employment: company, designation, from/to, last CTC (sensitive), reason for leaving. |
| CHR-007 | Identity: PAN, Aadhaar (masked `XXXX-XXXX-1234`, encrypted at rest), passport, UAN, ESI number. Viewing full value needs `corehr.employee.sensitive.view` and is audited. |
| CHR-008 | Employee number auto-generated (config-service sequence) or entered manually if tenant allows. |

### 2.2 Employment (effective-dated, S5)
| ID | Requirement |
|---|---|
| CHR-010 | Employment record: legal entity, org unit, position, designation, grade, manager, location, employment type, cost center, work mode (OFFICE/HYBRID/REMOTE), date of joining, probation end date. |
| CHR-011 | Every change has an effective date and reason; history is never overwritten (ADR 0005). |
| CHR-012 | Manager cannot be the employee themselves or create a cycle in the reporting chain. |
| CHR-013 | Profile shows current values plus timeline of all changes; "view as of" date picker. |

### 2.3 Status (S5)
| ID | Requirement |
|---|---|
| CHR-020 | Status + sub-status per domain model; transitions only through defined actions. |
| CHR-021 | Status changes publish `corehr.employee.status-changed.v1` with effective date. |

### 2.4 Lifecycle actions (S6)
| ID | Requirement |
|---|---|
| CHR-030 | Confirmation (end of probation), probation extension (with new end date and reason). |
| CHR-031 | Transfer (org unit/location/legal entity/manager), promotion (designation/grade), demotion; each may change position. |
| CHR-032 | Each action can require approval (template chosen by action type and conditions, via workflow-service). |
| CHR-033 | Rehire: a separated employee can be rehired; same person record, new employment period, optional new employee number. |
| CHR-034 | Lifecycle actions can generate letters (S7, via document-service). |

### 2.5 Productivity features (S6)
| ID | Requirement |
|---|---|
| CHR-040 | Directory: search by name, number, email, phone, designation, department, location; filters; card and table views. |
| CHR-041 | Custom fields: tenant-defined fields (text, number, date, dropdown, multi-select, boolean, file) grouped into sections, with per-field view/edit permissions. |
| CHR-042 | Import: Excel/CSV template download, column mapping, validation preview, error file, create or update mode, up to 10,000 rows per file (async job). |
| CHR-043 | Export: current filter to CSV/Excel, respecting field permissions. |
| CHR-044 | Bulk update: selected employees → change manager/location/custom field with effective date. |
| CHR-045 | Notes: private HR notes on an employee (visible only to HR roles), timestamped. |

## 3. Events
`corehr.employee.created.v1`, `corehr.employee.updated.v1`, `corehr.employment.changed.v1`, `corehr.employee.status-changed.v1`, `corehr.employee.joined.v1`, `corehr.employee.separated.v1`, `corehr.lifecycle.requested.v1`.

## 4. Screens
Employees (directory) · Add employee (wizard: personal → job → contact → documents) · Employee profile (tabs: Overview, Personal, Job, Family, Education, Experience, Documents, Timeline, Notes) · Import wizard · Lifecycle action dialogs.

## 5. Acceptance
- S5: create employee → number generated → searchable in < 5 s; future-dated manager change correct in current vs future views; Aadhaar masked and audited when revealed.
- S6: import 500 rows with 5 errors; promotion with 2-level approval and delegation.
