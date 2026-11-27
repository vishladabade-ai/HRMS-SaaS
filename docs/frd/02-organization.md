# FRD 02 + 07 — Organization & Position Management

**Owner service:** organization-service · **Users:** Organization Admin, Super HR Admin · **Build:** Sprint 4

## 1. Purpose
Model the company: legal entities, locations, org structure, job catalog, positions and calendars. Everything else (employees, payroll, leave rules, approvals) references these.

## 2. Functional requirements

### 2.1 Organization profile
| ID | Requirement |
|---|---|
| ORG-001 | Profile: display name, logo (PNG/SVG ≤ 1 MB), primary colour, website, industry, size band, default timezone, default currency, fiscal year start month. |
| ORG-002 | Logo and colour apply to the app shell, emails and generated documents. |

### 2.2 Legal entities
| ID | Requirement |
|---|---|
| ORG-010 | Legal entity: legal name, short name, country, registered address, CIN/LLPIN, PAN, TAN, GSTIN (optional), PF establishment code, ESI code, PT registration per state, LWF registration. |
| ORG-011 | At least one legal entity per tenant; one marked default. |
| ORG-012 | Statutory numbers are validated by format (PAN `AAAAA9999A`, TAN `AAAA99999A`, GSTIN 15 chars with checksum). |

### 2.3 Locations
| ID | Requirement |
|---|---|
| ORG-020 | Branch/office/work location: name, code, type (HQ, BRANCH, FACTORY, WAREHOUSE, CLIENT_SITE, REMOTE), legal entity, address, state (drives PT/LWF), timezone, holiday calendar, geo-coordinates + radius (for geofencing, used S8). |
| ORG-021 | A location can be deactivated only when no active employees are assigned. |

### 2.4 Org structure (effective-dated)
| ID | Requirement |
|---|---|
| ORG-030 | Org unit types are configurable (default: Business Unit, Division, Department, Sub-department, Team). |
| ORG-031 | Org unit: code, name, type, parent, legal entity (optional), cost center (optional), head position (optional), valid from. |
| ORG-032 | Tree changes (rename, move, merge, close) take an effective date; history preserved (ADR 0005). |
| ORG-033 | Closing an org unit requires that it has no active positions/employees on the effective date, or the user maps them to another unit in the same action. |
| ORG-034 | `GET /org-units/tree?asOf=` returns the tree on any date. |
| ORG-035 | Org chart view: by org unit (with head + headcount) and by reporting line (people, available after Core HR in S5). |

### 2.5 Job catalog
| ID | Requirement |
|---|---|
| ORG-040 | Designations: code, title, job family, description. |
| ORG-041 | Grades: code, name, rank (for comparisons such as "grade ≥ G5 needs extra approval"). |
| ORG-042 | Employment types: configurable list; flags `isContingent`, `hasProbation`, default probation months. |
| ORG-043 | Cost centers and business units: code, name, owner. |

### 2.6 Positions (module 07)
| ID | Requirement |
|---|---|
| ORG-050 | Position: code (auto), title (defaults from designation), org unit, designation, grade, location, employment type, reports-to position, budgeted FTE (default 1.0), budgeted annual cost (optional), status `OPEN/FILLED/FROZEN/CLOSED`, valid from. |
| ORG-051 | Creating or closing a position can require approval (workflow hook, active from S6). |
| ORG-052 | Filled FTE is maintained from core-hr events (`EmploymentChanged`); position becomes `FILLED` when filled FTE = budgeted FTE. |
| ORG-053 | Headcount report: approved vs filled vs vacant by org unit/location, as of a date. |

### 2.7 Calendars
| ID | Requirement |
|---|---|
| ORG-060 | Working week patterns (e.g., Mon–Fri; Mon–Sat with 2nd & 4th Saturday off), assignable per location. |
| ORG-061 | Company calendar of events (non-holiday: town halls, closures). Holidays themselves are managed in time-service (S9). |

## 3. Events
`org.org-unit.changed.v1`, `org.position.changed.v1`, `org.location.changed.v1`, `org.legal-entity.changed.v1`, `org.job-catalog.changed.v1` (designation/grade/employment type).

## 4. Screens
Settings → Organization: Profile · Legal entities · Locations · Structure (tree editor with effective date picker) · Job catalog (tabs) · Positions (list + vacancy filter) · Org chart · Calendars.

## 5. Acceptance (Sprint 4)
- 3-level tree with 50 positions created through UI and API.
- Reorg dated next month: today's chart unchanged; chart "as of next month" shows the new structure.
- Headcount report shows approved = 50, filled = 0.
