# HRMS – Detailed Sprint Plan (40 Sprints / 80 Weeks)

**Architecture:** Spring Boot microservices · MySQL 8.4 (DB per service) · Kafka · Redis · Keycloak · Flowable · React + TypeScript · React Native · Kubernetes

**Assumptions**
- 2-week sprints, 10 working days
- Team: 1 Tech Lead, 4 Backend, 2 Frontend, 1 Mobile (from Sprint 8), 1 DevOps, 1–2 QA, 1 Product Owner, 1 HR/Payroll domain expert
- Capacity ≈ 80–90 story points per sprint; 10–15% reserved for bugs and tech debt
- API convention: `/api/v1/{service}/{resource}` via gateway
- Every table has: `id (UUID)`, `tenant_id`, `created_at/by`, `updated_at/by`, `version`, `deleted_at`

**Definition of Done (applies to every story)**
- OpenAPI documented, standard response/error envelope
- Tenant isolation test passes
- Permission checks (module / feature / action)
- Audit event emitted for create/update/delete
- Unit + Testcontainers integration tests (≥70% domain coverage)
- Contract tests for APIs consumed by other services
- UI: search, filter, sort, server-side pagination, export where listed
- Metrics, logs, traces visible in Grafana
- Code reviewed, security scan clean, deployed to QA

---

## Release map

| Release | Sprint | Week | Content |
|---|---|---|---|
| Internal Alpha | 7 | 14 | Platform core, Org, Core HR, Workflow, Docs, Notifications, ESS/MSS |
| Pilot | 10 | 20 | + Attendance, Leave, Shifts |
| **MVP (R1)** | 15 | 30 | + India Payroll, basic Exit, trials & manual billing |
| R2 | 19 | 38 | + Recruitment, Onboarding |
| R3 | 23 | 46 | + Performance, Learning, Succession, Engagement |
| R4 | 28 | 56 | + Expense, Benefits, Loans, Compensation, Assets, Projects |
| R5 | 31 | 62 | + Helpdesk, ER Cases, Knowledge, Safety |
| R6 | 35 | 70 | + Compliance, Contingent, Global Mobility, IR, Workforce Planning |
| **R7 (Full)** | 40 | 80 | + BI, Integrations, Automated Billing, Hardening |

---

# PHASE 0 – FOUNDATION (Weeks 1–6)

## Sprint 1 — Repository, Infrastructure & Platform Design (Weeks 1–2)

**Goal:** Every developer can run the full stack locally; CI/CD deploys to dev; Platform and core domains are designed.
**Services:** none functional yet (hello-service only)
**Depends on:** —

| Track | Tasks |
|---|---|
| Tech Lead | ADRs: tenancy (shared schema + `tenant_id`), DB-per-service, event standard (CloudEvents envelope, Avro/JSON schema), API standard, effective dating, service boundaries, ID strategy (UUIDv7) |
| Backend | Maven multi-module skeleton in `backend/` (`platform-libs/`, `gateway/`, `services/`, `bff/`); parent POM with managed versions; Maven Wrapper; Spotless + Checkstyle; ArchUnit rules; hello-service |
| DevOps | `docker-compose.yml`: MySQL 8.4, Kafka (KRaft), Schema Registry, Redis, Keycloak, MinIO, OpenSearch, Mailpit; GitHub Actions (build, test, Sonar, Trivy, image push); Terraform dev env (VPC, K8s cluster, RDS MySQL, Redis, S3); Helm base chart; ArgoCD |
| Frontend | Vite + React + TS repo, ESLint/Prettier, folder structure, design-system choice (shadcn/ui or Ant Design) |
| Product | **Platform FRD**, Organization FRD, Core HR FRD, Auth/RBAC FRD; **shared domain model** (Tenant, LegalEntity, OrgUnit, Position, Employee, Employment); permission catalog v1 |
| Platform design | Plan & pricing model; module catalog with dependencies (e.g., Payroll → Core HR); DB design for `tenant`, `plan`, `plan_module`, `subscription`, `entitlement`, `invoice`, `payment`; Platform Owner screen mockups |
| QA | Test strategy, test environments, test data approach |

**Acceptance criteria**
- [ ] `docker compose up` starts all infra in < 3 min
- [ ] PR → CI → image → ArgoCD deploys hello-service to dev
- [ ] ADRs reviewed and merged
- [ ] Platform DB design and mockups approved

**Demo:** hello-service live in dev; walk-through of ADRs and Platform mockups.

---

## Sprint 2 — Shared Libraries & API Gateway (Weeks 3–4)

**Goal:** Reusable libraries that every service will use; secure gateway in front.
**Services:** gateway, platform-service (skeleton)
**Depends on:** Sprint 1

| Track | Tasks |
|---|---|
| `common-web` | `ApiResponse<T>`, `ApiError` (code, message, field errors, traceId), global exception handler, `PageRequest` parser (`page,size,sort,filter`), filter DSL (`field:op:value`) |
| `common-tenant` | `TenantContext` (ThreadLocal + Reactor context), servlet filter reading `X-Tenant-Id`, Hibernate `@TenantId`, tenant `StatementInspector` guard, composite `(tenant_id, id)` key conventions, Kafka producer/consumer interceptors |
| `common-security` | JWT → `HrmsPrincipal` (userId, tenantId, roles, permissions, employeeId), `@RequiresPermission("module.feature.action")`, method security config |
| `common-audit` | `BaseEntity` (audit fields, version, soft delete), Hibernate listener → `AuditEvent` (before/after diff) |
| `common-events` | Event envelope, outbox table + relay (polling publisher), `processed_event` table + `@IdempotentListener` |
| `common-test` | Testcontainers base (MySQL, Kafka, Keycloak), tenant test helper, `assertTenantIsolation()` |
| Gateway | Spring Cloud Gateway routes, JWT validation, tenant extraction, Redis rate limiter, CORS, correlation ID, request logging |
| Platform | platform-service project on shared libs; Flyway migrations for platform tables; entitlement-check contract for gateway |
| DevOps | OpenTelemetry Java agent, Prometheus, Grafana, Loki, Tempo, Sentry; dashboards template per service |
| QA | Automated isolation test pattern; API test framework (RestAssured) |

**Acceptance criteria**
- [ ] Request without token → 401; wrong permission → 403 with standard error
- [ ] Cross-tenant read blocked by Hibernate filter, and native SQL without `tenant_id` rejected by the statement guard
- [ ] Outbox event delivered exactly once to consumer under restart test
- [ ] Full trace visible gateway → service → DB → Kafka

**Demo:** trace in Tempo, isolation test run, rate limit hit.

---

## Sprint 3 — Platform Core, Identity, Audit, Config (Weeks 5–6)

**Goal:** Product Owner can create tenants; each tenant admin can log in.
**Services:** platform-service, identity-service, audit-service, config-service
**Depends on:** Sprint 2
**Modules:** 01 (core), 03, 39 (basic), 40 (basic)

| Track | Tasks |
|---|---|
| platform-service | Tenant registration, tenant CRUD, activate/deactivate/suspend, plans, module & feature catalog, plan→module mapping, entitlements API (`GET /entitlements/{tenantId}`), platform configuration; publishes `TenantCreated`, `TenantSuspended`, `EntitlementsChanged` |
| identity-service | On `TenantCreated`: create Keycloak organization/realm + first admin; user invite; roles; permission matrix; custom roles; user groups; role assignment |
| Keycloak | MFA (TOTP), Google/Microsoft IdP, password policy, lockout, email verification, session limits, token lifetimes (access 15 min, refresh rotating) |
| audit-service | Consume `AuditEvent` → append-only table (partitioned by month), search API (by entity, user, date) |
| config-service | Tenant settings, number sequences (`EMP-{YYYY}-{seq}`), timezone, currency, date format, language |
| Gateway | Entitlement check (cached in Redis, invalidated on `EntitlementsChanged`) |
| Frontend | App shell, login (Keycloak OIDC PKCE), layout, permission-aware menu, orval API client, i18n; **Platform Owner screens**: dashboard (basic counts), tenant list/create/detail, plans, catalog |
| QA | E2E: create tenant → admin login → create role → assign |

**Key tables:** `tenant`, `plan`, `plan_module`, `module`, `feature`, `entitlement`, `role`, `permission`, `role_permission`, `user_role`, `audit_log`, `tenant_setting`, `number_sequence`

**Acceptance criteria**
- [ ] Product Owner creates Tenant A & B with different plans
- [ ] Tenant admin receives invite, sets password, enables MFA, logs in
- [ ] Module not in plan → hidden in menu and API returns 403 `MODULE_NOT_ENTITLED`
- [ ] Custom role with limited permissions works end-to-end
- [ ] Audit shows who created each tenant/role

**Demo:** two tenants, two admins, different menus based on plan.

---

# PHASE 1 – ORGANIZATION, CORE HR & SHARED ENGINES (Weeks 7–14)

## Sprint 4 — Organization Service (Weeks 7–8)

**Goal:** Tenant admin can model the full company structure.
**Services:** organization-service
**Depends on:** Sprint 3
**Modules:** 02, 07 (core)

| Track | Tasks |
|---|---|
| Backend | Organization profile & branding (logo via MinIO pre-signed URL); legal entities; branches; office/work locations (with geo-coordinates for later geofencing); departments & sub-departments (tree, closure table); business units; cost centers; designations; job grades; employment types; company calendar; working week config |
| Backend | Positions: create, code, budget, approved headcount, parent position, status, approval hook; **effective dating** (`valid_from`, `valid_to`) for org units and positions; `GET /org-chart?asOf=` |
| Events | `OrgUnitCreated/Changed`, `PositionCreated/Changed/Closed` |
| Frontend | Admin setup screens for all masters, org tree editor (drag/drop), org chart viewer, position list with vacancy indicator |
| QA | Effective-dated query tests; tree integrity tests |

**Key tables:** `legal_entity`, `branch`, `location`, `org_unit`, `org_unit_closure`, `designation`, `grade`, `employment_type`, `cost_center`, `business_unit`, `position`, `work_calendar`

**Acceptance criteria**
- [ ] 3-level department tree with 50 positions created
- [ ] Org chart as of past date shows old structure after a reorg
- [ ] Position shows approved vs filled (filled = 0 until Core HR)

**Demo:** build sample company, reorg, view history.

---

## Sprint 5 — Core HR: Employee Master (Weeks 9–10)

**Goal:** HR can create and maintain employee records with full history.
**Services:** core-hr-service
**Depends on:** Sprint 4
**Modules:** 06 (core)

| Track | Tasks |
|---|---|
| Backend | Employee: personal, contact, address, family, emergency contacts, education, previous employment, identity numbers (PAN, Aadhaar masked & encrypted) |
| Backend | `employment` (effective-dated): legal entity, department, designation, grade, manager, location, position, employment type, cost center |
| Backend | Employee ID from config-service sequence; status + sub-status state machine (Pre-Joining → Active/Probation → Active/Confirmed → Notice → Separated; Suspended; Inactive) |
| Backend | Local cache of org data via org events; position filled count updated via `EmployeeAssignedToPosition` |
| Events | `EmployeeCreated`, `EmployeeUpdated`, `EmploymentChanged`, `EmployeeStatusChanged` |
| Search | OpenSearch indexer consuming employee events; directory search API |
| Frontend | Employee list (filters: dept, location, status, grade), create wizard, profile page with tabs, employment history timeline |
| QA | Field-level encryption test, history correctness, search sync |

**Key tables:** `employee`, `employee_address`, `employee_family`, `employee_education`, `employee_prev_employment`, `employment`, `employee_status_history`

**Acceptance criteria**
- [ ] Create employee → ID auto-generated → appears in search in < 5 s
- [ ] Manager change effective next month: current view unchanged, future view shows new manager
- [ ] PAN/Aadhaar masked in UI and encrypted at rest

**Demo:** create 10 employees, future-dated transfer, directory search.

---

## Sprint 6 — Lifecycle Events, Bulk Ops, Workflow Engine (Weeks 11–12)

**Goal:** Configurable approvals available to every service; HR can run lifecycle actions and bulk loads.
**Services:** core-hr-service, workflow-service
**Depends on:** Sprint 5
**Modules:** 06 (lifecycle), 26 (workflow engine part)

| Track | Tasks |
|---|---|
| workflow-service | Flowable embedded; approval template API (steps, approver types: manager, manager's manager, role, specific user, dept head); sequential, parallel, conditional (amount, grade, dept); delegation (out-of-office); escalation timers; auto-approve rules; approval inbox API; history |
| Integration pattern | `ApprovalRequested` event → workflow → `ApprovalCompleted{approved/rejected}` → origin service applies change; reusable `ApprovalClient` in `common-workflow` lib |
| core-hr-service | Probation (period, extension), confirmation, transfer, promotion, demotion, rehire, all via approval; employee timeline; notes; custom fields (MySQL JSON validated against config-service definitions) |
| Bulk | Spring Batch import (Excel/CSV), validation, error report download, partial commit option; export; bulk update (e.g., change manager for 50) |
| Frontend | Approval template designer (form-based), approval inbox, lifecycle action dialogs, import wizard with error preview |
| QA | Parallel/conditional approval scenarios, delegation, 5,000-row import performance |

**Key tables:** Flowable tables, `approval_template`, `approval_request`, `delegation`, `lifecycle_event`, `custom_field_value`, `import_job`

**Acceptance criteria**
- [ ] Import 500 employees with 5 bad rows → 495 created, error file lists 5
- [ ] Promotion > grade G5 needs 2-level approval; delegated approver can approve
- [ ] Unanswered approval escalates after configured hours

**Demo:** bulk import, promotion through 2 levels with delegation.

---

## Sprint 7 — Documents, Notifications, ESS/MSS, Platform Operations (Weeks 13–14)

**Goal:** Employees and managers can use the system; platform team can support tenants.
**Services:** document-service, notification-service, bff, platform-service
**Depends on:** Sprint 6
**Modules:** 28 (core), 37 (core), 24, 25 (base), 01 (operations)

| Track | Tasks |
|---|---|
| document-service | Categories; upload via pre-signed URL; virus scan (ClamAV); versioning; expiry tracking; access rules (owner, HR, manager); letter templates (Thymeleaf → OpenHTMLtoPDF); generate letter API |
| notification-service | Channels: in-app (SSE/WebSocket), email (SES/SMTP), push (Firebase); templates with variables and language; user preferences; event-driven rules (`on EmployeeCreated send welcome`); delivery log & retries |
| bff | Aggregated endpoints for ESS/MSS dashboards |
| Frontend ESS | My dashboard, my profile, my documents, profile update requests (approval) |
| Frontend MSS | Team directory, approvals inbox, team org view |
| Frontend | Notification bell, notification center |
| **Platform ops** | Global audit logs (cross-tenant, Product Owner only); platform announcements (to all/selected tenants); Platform Support role with **consent-based, time-boxed tenant access** (tenant admin approves, auto-expires, every action audited) |
| QA | E2E employee journey; support access expiry test |

**Acceptance criteria**
- [ ] Employee requests address change → manager approves → email + in-app sent → audit shows diff
- [ ] Generated letter PDF uses tenant logo
- [ ] Support user can access tenant only after admin approval and loses access after expiry

**Demo / Internal Alpha:** full employee + manager flow; platform announcement visible to tenants.

---

# PHASE 2 – ATTENDANCE, LEAVE & SHIFTS (Weeks 15–20)

## Sprint 8 — Attendance (Weeks 15–16)

**Goal:** Daily attendance on web and mobile.
**Services:** time-service; mobile app v1
**Depends on:** Sprint 7
**Modules:** 09 (core)

| Track | Tasks |
|---|---|
| Backend | Punch API (web/mobile/source), GPS capture, geofence config per location (radius/polygon) and validation, selfie optional; daily attendance record computation (first-in/last-out, total hours); WFH/hybrid marking; breaks; missing punch detection job; regularization request via workflow |
| Backend | Local employee + location cache via events |
| Mobile | React Native (Expo): login (OIDC), check-in/out with location, history, push setup |
| Frontend | Attendance dashboard (employee/manager/HR), daily attendance grid, regularization screens |
| QA | Geofence edge cases, timezone tests, offline punch sync |

**Key tables:** `punch`, `daily_attendance`, `geofence`, `regularization_request`

**Acceptance criteria**
- [ ] Punch inside geofence accepted; outside rejected (or flagged, per policy)
- [ ] Missing punch flagged next morning; regularization approved updates record
- [ ] Employee in different timezone gets correct date

**Demo:** mobile check-in, manager regularization approval.

---

## Sprint 9 — Leave & Holidays (Weeks 17–18)

**Goal:** Full leave cycle with accruals and policies.
**Services:** time-service
**Depends on:** Sprint 8
**Modules:** 10

| Track | Tasks |
|---|---|
| Backend | Leave types (configurable, no hard-coded types); policies (eligibility by grade/location/employment type/gender, accrual frequency, max balance, rounding, negative balance, sandwich rule, notice required); entitlement; accrual job (ShedLock); balance ledger (every change is a ledger entry) |
| Backend | Apply/cancel/modify; half-day; short leave; LWP; multi-level approval; carry-forward & encashment year-end job; comp-off earn (from attendance) & use; holiday calendars per location; restricted holidays; blackout periods |
| Events | `LeaveApproved`, `LeaveCancelled` (consumed by attendance & later payroll) |
| Frontend | Leave policy builder, apply leave, balance view, team leave calendar, holiday calendar |
| Mobile | Apply leave, approve leave, balance |
| QA | Accrual math cases, year-end run, overlapping leave, sandwich rule |

**Key tables:** `leave_type`, `leave_policy`, `leave_ledger`, `leave_request`, `holiday_calendar`, `holiday`, `comp_off`

**Acceptance criteria**
- [ ] Monthly accrual of 1.5 days posts correctly for 1,000 employees
- [ ] Half-day leave via mobile → approved → balance and attendance updated
- [ ] Year-end: carry-forward capped, excess marked for encashment

**Demo:** policy setup to application to approval to balance.

---

## Sprint 10 — Shifts, Rostering, Month-End Close (Weeks 19–20)

**Goal:** Shift-based companies supported; attendance ready for payroll.
**Services:** time-service, integration-service (biometric basic)
**Depends on:** Sprint 9
**Modules:** 09 (full), 11

| Track | Tasks |
|---|---|
| Backend | Shift definitions (timings, grace, half-day threshold, night shift crossing midnight); rotation patterns; assignment; flexible hours; weekly off rules; roster (weekly/monthly) builder; shift swap with approval; coverage view |
| Backend | Late arrival, early departure, half-day, overtime computation; attendance import (CSV/biometric export); basic biometric push endpoint |
| Backend | Attendance period lock → monthly summary (present, absent, LWP, OT hours) → `AttendancePeriodLocked` event |
| Frontend | Shift & roster planner, swap requests, attendance reports, lock screen |
| Pilot | **Pilot customer onboarding**: data migration, configuration, training |
| QA | Night-shift tests, roster conflicts, lock prevents edits |

**Acceptance criteria**
- [ ] Night shift 22:00–06:00 computes on correct date
- [ ] Locked month cannot be changed without unlock permission (audited)
- [ ] Monthly summary matches manual calculation for pilot sample

**Demo / Pilot start:** pilot company live on attendance & leave.

---

# PHASE 3 – PAYROLL (INDIA), EXIT, COMMERCIAL READINESS (Weeks 21–30)

## Sprint 11 — Salary Setup (Weeks 21–22)

**Goal:** Salary structures and employee salaries defined.
**Services:** payroll-service
**Depends on:** Sprint 10
**Modules:** 14 (setup)

| Track | Tasks |
|---|---|
| Backend | Salary components (earning/deduction/employer contribution/reimbursement, taxable, PF/ESI applicable flags, formula expressions e.g. `BASIC * 0.40`); safe expression engine; structure templates; CTC breakup calculator; employee salary assignment (effective-dated, versioned); payroll groups & calendars; OT pay rules |
| Backend | Local employee snapshot from core-hr events; bank details (encrypted) |
| Frontend | Component designer, structure builder with live CTC preview, employee salary screen |
| Domain expert | Validate component and formula library for Indian payroll |
| QA | Formula edge cases, rounding rules |

**Key tables:** `salary_component`, `salary_structure`, `structure_component`, `employee_salary`, `payroll_group`, `payroll_calendar`

**Acceptance criteria**
- [ ] ₹12 LPA CTC splits correctly per structure; totals reconcile to CTC
- [ ] Salary revision effective mid-month stored as new version

**Demo:** build structure, assign to employees.

---

## Sprint 12 — Payroll Run Engine (Weeks 23–24)

**Goal:** Monthly payroll calculated, previewed and approved.
**Services:** payroll-service
**Depends on:** Sprint 11
**Modules:** 14 (processing)

| Track | Tasks |
|---|---|
| Backend | Payroll inputs: attendance/leave summary (from events), one-time earnings/deductions upload; pro-ration (LWP, mid-month join/exit); payroll run with Spring Batch (partitioned by employee batches); `BigDecimal` everywhere; **run snapshot** (inputs + rule versions + results) |
| Backend | Preview; validation rules (negative net, missing bank, >X% variance); variance report vs last month; approval via workflow; run states (Draft → Calculated → Approved → Locked) |
| Frontend | Payroll run wizard, input upload, preview grid, employee drill-down, variance report |
| QA | Pro-ration cases, 1,000-employee performance, rerun idempotency |

**Key tables:** `payroll_run`, `payroll_input`, `payroll_result`, `payroll_result_line`, `payroll_snapshot`

**Acceptance criteria**
- [ ] 1,000 employees calculated in < 5 min
- [ ] Each payslip line traceable to inputs and formula version
- [ ] Re-running a Draft run gives identical results

**Demo:** complete run for pilot data (without statutory yet).

---

## Sprint 13 — Statutory Deductions (Weeks 25–26)

**Goal:** India statutory calculations correct and signed off.
**Services:** payroll-service
**Depends on:** Sprint 12
**Modules:** 14 (statutory), 32 (calculation rules)

| Track | Tasks |
|---|---|
| Backend | PF (employee/employer, EPS/EPF split, wage ceiling, VPF, opt-out rules); ESI (eligibility threshold, contribution periods); Professional Tax (state slabs, half-yearly states); TDS (old/new regime, slabs, standard deduction, rebate, surcharge, cess, monthly projection) |
| Backend | Tax declarations (80C, 80D, HRA, home loan, etc.), proof submission and verification, regime selection window |
| Backend | Statutory rules as **versioned data tables** (financial year, state) |
| Frontend | Tax declaration (ESS), proof upload, HR verification screen, statutory config screens |
| Domain expert | Build **golden test suite (≥200 cases)** |
| QA | Run golden suite in CI on every build |

**Key tables:** `statutory_rule_set`, `pf_rule`, `esi_rule`, `pt_slab`, `tax_slab`, `tax_declaration`, `tax_proof`

**Acceptance criteria**
- [ ] 100% golden cases pass
- [ ] Changing FY rules does not alter locked historical runs
- [ ] Domain expert sign-off

**Demo:** payslip with PF, ESI, PT, TDS for sample employees.

---

## Sprint 14 — Payroll Outputs & Corrections (Weeks 27–28)

**Goal:** Payroll can be paid, corrected and audited.
**Services:** payroll-service, document-service
**Depends on:** Sprint 13
**Modules:** 14 (outputs), 24 (payroll ESS)

| Track | Tasks |
|---|---|
| Backend | Payslip PDF (template per tenant), password-protected option, bulk generation & email; bank transfer file (NEFT + bank formats); payroll lock; reprocess; retro payroll & arrears (diff vs locked snapshot); reconciliation report; payroll audit history; payroll register & statutory summaries |
| Frontend ESS | My payslips, my salary, my tax documents |
| Frontend HR | Lock/unlock, bank file download, arrears screen, reports |
| Pilot | **Parallel run month 1**: compare with pilot's current payroll |
| QA | Arrears scenarios, bank file format validation |

**Acceptance criteria**
- [ ] Back-dated increment generates correct arrears in next run
- [ ] Bank file accepted by bank format validator
- [ ] Parallel run month 1: all differences explained and resolved

**Demo:** pay a full month, then retro correction.

---

## Sprint 15 — Basic Exit, Commercial Readiness, MVP Release (Weeks 29–30)

**Goal:** Sellable MVP.
**Services:** core-hr-service, payroll-service, platform-service, reporting (basic)
**Depends on:** Sprint 14
**Modules:** 35 (basic), 01 (commercial), 36 (basic)

| Track | Tasks |
|---|---|
| Exit | Resignation submit/approve/withdraw; notice period & LWD calculation; waiver; **exit saga** (IT/Finance/HR/Manager clearance tasks); F&F (leave encashment, salary till LWD, gratuity, recoveries, notice pay); F&F approval; relieving & experience letters; deactivation (`EmployeeSeparated` → identity disables login) |
| **Platform commercial** | Free trial (14/30 days) with auto-expiry; subscription lifecycle (start, renew, expire → grace → read-only → suspended); manual invoice generation & payment recording; per-tenant usage (active employees, users, storage); tenant support tickets (tenant admin → platform team); platform dashboard (MRR, trials, expiring) |
| Reports | Headcount, joiners/leavers, attendance summary, leave summary, payroll register (CSV/Excel/PDF) |
| DevOps | Production environment, backups + restore test, runbooks, on-call alerts, status page |
| QA | **Parallel run month 2**; load test (10,000 employees payroll, 500 concurrent users); external **penetration test** |

**Acceptance criteria**
- [ ] Pilot payroll matches to the rupee for 2 consecutive months
- [ ] F&F for resigned employee correct and signed off
- [ ] New tenant can self-register for trial and gets read-only after expiry
- [ ] No critical/high pen-test findings open

**MVP Release (R1)** 🚀

---

# PHASE 4 – RECRUITMENT & ONBOARDING (Weeks 31–38)

## Sprint 16 — Requisitions, Jobs, Career Portal (Weeks 31–32)

**Services:** recruitment-service · **Modules:** 04 · **Depends on:** org positions (S4), workflow (S6)

| Track | Tasks |
|---|---|
| Backend | Manpower requisition (linked to vacant/new position, budget check) with approval; job positions; job description library; job posting (internal/external, publish dates); public career portal API (tenant subdomain, no login) |
| Backend | Candidate registration, resume upload (document-service), consent capture (DPDP) |
| Gateway | Public routes with separate rate limits and CAPTCHA |
| Frontend | Requisition form & approval, job builder, branded career page |

**Acceptance:** requisition approved → job published → candidate applies from public page.

---

## Sprint 17 — Candidate Pipeline & Interviews (Weeks 33–34)

**Modules:** 04

| Track | Tasks |
|---|---|
| Backend | Resume parsing (library/API) → structured profile; candidate DB & OpenSearch search; duplicate detection; configurable pipeline stages; shortlisting; interview scheduling (panel, slots, calendar invite .ics); interviewer feedback & scorecards; evaluation summary; agencies (portal access, submissions); employee referrals (with referral tracking) |
| Frontend | Kanban pipeline, candidate profile, interview scheduler, feedback form, agency portal |

**Acceptance:** candidate moves stages; panel receives invites; feedback aggregated.

---

## Sprint 18 — Offers & Background Verification (Weeks 35–36)

**Modules:** 04

| Track | Tasks |
|---|---|
| Backend | Salary negotiation notes; offer creation with CTC breakup (from payroll structure API); offer approval; offer letter generation; candidate portal accept/reject with e-sign; BGV vendor hook + manual checklist; candidate email/SMS templates; `OfferAccepted` → core-hr creates **Pre-Joining** employee |
| Frontend | Offer builder, offer approval, candidate offer page |

**Acceptance:** accepted offer creates Pre-Joining employee with correct position, CTC, DOJ.

---

## Sprint 19 — Onboarding (Weeks 37–38) → **Release 2**

**Services:** core-hr-service (onboarding) · **Modules:** 05

| Track | Tasks |
|---|---|
| Backend | Pre-joining portal (personal, address, bank, IDs, education, previous employment); document collection & verification; e-signed employment agreement; policy acceptance; onboarding checklist templates (per dept/location); tasks to IT/Admin (asset, system access); induction scheduling; buddy assignment; 30/60/90-day plans; activation on DOJ → `EmployeeJoined` |
| Reports | Recruitment analytics: time-to-hire, source effectiveness, funnel |
| Frontend | Pre-joining portal, HR onboarding tracker, new joiner dashboard |

**Acceptance:** candidate → pre-joiner → active employee with no re-keying of data.

---

# PHASE 5 – TALENT (Weeks 39–46)

## Sprint 20 — Goals & Performance Cycles (Weeks 39–40)

**Services:** talent-service · **Modules:** 19 (goals)

| Track | Tasks |
|---|---|
| Backend | Cycle config (annual/half-yearly/quarterly, phases, eligibility); goal library; individual/team/department goals; cascading; KPIs, KRAs, OKRs (key results with progress); weightage validation; check-ins |
| Frontend | Cycle setup, goal sheet, manager goal assignment, progress updates |

**Acceptance:** dept goal cascades to team and individuals; weightage must total 100%.

---

## Sprint 21 — Appraisals & Calibration (Weeks 41–42)

**Modules:** 19

| Track | Tasks |
|---|---|
| Backend | Self, manager, peer, 360 (reviewer nomination, anonymity); rating scales; competency framework & assessment; calibration (bell-curve view, adjust); review meetings; feedback history; appraisal approval; increment & promotion recommendations (handoff event); PIP (goals, check-ins, outcome); 9-box |
| Frontend | Review forms, 360 nomination, calibration board, 9-box grid, PIP tracker |

**Acceptance:** full cycle self → manager → calibration → final rating → recommendation recorded.

---

## Sprint 22 — Learning & Development (Weeks 43–44)

**Modules:** 20

| Track | Tasks |
|---|---|
| Backend | Categories, programs, sessions & calendar, trainers; online (link/video/SCORM-lite) and classroom; assignment (individual, by rule, mandatory); attendance; feedback; materials; skills catalog & employee skills; skill gap vs role; certifications with expiry alerts; learning paths; progress; effectiveness (pre/post) |
| Frontend | Course catalog, my learning, trainer view, skill matrix |

**Acceptance:** mandatory training auto-assigned to new joiners; certificate expiry reminder sent.

---

## Sprint 23 — Succession, Internal Mobility, Engagement (Weeks 45–46) → **Release 3**

**Modules:** 21, 22, 23

| Track | Tasks |
|---|---|
| Succession | Career paths, development plans, talent pools, HiPo flag, critical positions, successor nomination & readiness, leadership pipeline |
| Mobility | Internal job postings, applications, internal interviews, selection, mobility approval → core-hr transfer/promotion |
| Engagement | Announcements, news feed, surveys & polls (anonymous option), recognition & badges, birthday/anniversary reminders, suggestion box, internal events, engagement analytics |
| Frontend | Succession board, internal jobs, social feed, survey builder |

**Acceptance:** internal application approved → transfer executed in core-hr with history.

---

# PHASE 6 – MONEY & OPERATIONS (Weeks 47–56)

## Sprint 24 — Expense & Travel (Weeks 47–48)

**Services:** benefits-expense-service · **Modules:** 18

| Track | Tasks |
|---|---|
| Backend | Categories, policies (limits by grade/city), claims with receipts (OCR optional), travel request & approval, booking details, advances & settlement, mileage, per-diem; verification; multi-level approval; reimbursement → `ReimbursementApproved` → payroll; rejection; audit |
| Frontend/Mobile | Submit claim with photo receipt, approve on mobile |

**Acceptance:** approved claim appears in next payroll as reimbursement.

---

## Sprint 25 — Benefits & Loans (Weeks 49–50)

**Modules:** 16, 17

| Track | Tasks |
|---|---|
| Benefits | Plans, eligibility, enrollment windows, dependents, health/life/group insurance, flexible benefits, meal/transport, renewal, claims, gratuity records |
| Loans | Categories, eligibility, limits, interest (flat/reducing), EMI schedule, approval, disbursement, payroll EMI deduction, prepayment, settlement, closure, outstanding tracking; recovery in F&F |
| Frontend | Enrollment, loan request & schedule view |

**Acceptance:** loan EMI deducted monthly; balance recovered in F&F on exit.

---

## Sprint 26 — Compensation (Weeks 51–52)

**Services:** payroll-service (compensation) · **Modules:** 15

| Track | Tasks |
|---|---|
| Backend | Salary bands & grades, benchmark data, compensation structures, increment cycles, revision worksheets (pre-filled with performance recommendations, budget pool), variable pay, bonus & incentive planning, equity records, approval, apply → new effective-dated salary; history; analytics |
| Documents | Increment & revision letters bulk-generated |
| Frontend | Manager worksheet with budget meter, HR overview |

**Acceptance:** approved revision cycle updates salaries effective April 1 and issues letters.

---

## Sprint 27 — Assets & Inventory (Weeks 53–54)

**Services:** asset-service · **Modules:** 29

| Track | Tasks |
|---|---|
| Backend | Categories (laptop, desktop, mobile, accessories), registration, purchase details, inventory, assignment, acknowledgment, return, transfer, maintenance, repair, warranty, depreciation, lost/damaged with recovery; hooks: onboarding task → assign; exit saga → asset clearance |
| Frontend | Asset register, assign/return, my assets (ESS) |

**Acceptance:** exit clearance blocked until assigned assets returned.

---

## Sprint 28 — Projects & Resources (Weeks 55–56) → **Release 4**

**Services:** project-service · **Modules:** 13

| Track | Tasks |
|---|---|
| Backend | Clients, projects, project roles, allocation % with capacity check, availability, timesheets (billable/non-billable), approval, utilization, bench, allocation history, project cost (from payroll cost rates) |
| Frontend | Resource planner, timesheet entry, utilization dashboard |

**Acceptance:** allocation >100% warned; utilization report correct.

---

# PHASE 7 – SUPPORT & EMPLOYEE RELATIONS (Weeks 57–62)

## Sprint 29 — HR Helpdesk (Weeks 57–58)

**Services:** servicedesk-service · **Modules:** 26 (tickets)

| Track | Tasks |
|---|---|
| Backend | Ticket categories, auto-assignment rules, priority, SLA policies & timers, escalation, internal comments, attachments, resolution, CSAT rating, reports |
| Frontend | Raise ticket (ESS), agent console, SLA dashboard |

**Acceptance:** SLA breach triggers escalation notification.

---

## Sprint 30 — Employee Relations Cases (Weeks 59–60)

**Services:** case-service (separate DB) · **Modules:** 27

| Track | Tasks |
|---|---|
| Backend | Grievances, complaints, harassment (POSH), anonymous whistleblower channel, confidential cases, assignment to investigators, investigation workflow, evidence vault (encrypted), disciplinary & corrective actions, resolution, closure; **every read audited**; no default HR access |
| Frontend | Restricted case console, anonymous reporting page |

**Acceptance:** only assigned investigators see a case; all access logged.

---

## Sprint 31 — Knowledge, Policies, Safety & Wellness (Weeks 61–62) → **Release 5**

**Modules:** 30, 31

| Track | Tasks |
|---|---|
| Knowledge | Knowledge base, FAQs, handbook, policy categories, versioning, approval, publishing, acknowledgment tracking, review/expiry, department-specific access, search |
| Safety | Incident reporting (mobile), accidents, inspections, risk assessments, safety training link to L&D, occupational health records, wellness programs & campaigns, reports |

**Acceptance:** new policy version requires re-acknowledgment; compliance report shows pending.

---

# PHASE 8 – COMPLIANCE & GLOBAL OPERATIONS (Weeks 63–70)

## Sprint 32 — Statutory Compliance (Weeks 63–64)

**Services:** payroll-service (compliance) · **Modules:** 32

| Track | Tasks |
|---|---|
| Backend | Labour-law rule packs; minimum wage validation; working-hour & OT compliance checks; challans (PF ECR, ESI, PT); statutory returns; due-date calendar & reminders; Form 16 (Part A/B); statutory registers; LWF; bonus act; maternity benefit records; compliance document store & audit |

**Acceptance:** PF ECR file validates; Form 16 generated for all employees.

---

## Sprint 33 — Contingent Workforce (Weeks 65–66)

**Services:** core-hr-service (contingent) · **Modules:** 08

| Track | Tasks |
|---|---|
| Backend | Vendors, contractors, consultants, freelancers, temps; contracts (create, renew, expiry alerts); onboarding; attendance via time-service; allocation; vendor employee tracking; payments; compliance docs; contract labour records; exit |

**Acceptance:** contract expiry alert 30 days prior; contractor attendance feeds vendor invoice.

---

## Sprint 34 — Global Mobility & Industrial Relations (Weeks 67–68)

**Modules:** 33, 34

| Track | Tasks |
|---|---|
| Mobility | International assignments, relocation, visa/work permit/passport tracking with expiry alerts, immigration docs, relocation expenses, international benefits, tax coordination notes, approval, closure |
| IR | Unions, members, CBAs, labour agreements, disputes, worker representation, negotiation history, renewal, reports |

**Acceptance:** visa expiry alert; assignment end triggers repatriation tasks.

---

## Sprint 35 — Workforce Planning & Exit Enhancements (Weeks 69–70) → **Release 6**

**Modules:** 12, 35 (full)

| Track | Tasks |
|---|---|
| Planning | Demand/supply planning, hiring plan → requisitions, capacity & skill-based planning, resource gap, scenario modelling, headcount & cost forecasting |
| Exit | Exit interviews & feedback, knowledge transfer & project handover tasks, document clearance, alumni portal, rehire eligibility, exit reports |

**Acceptance:** scenario "+20% engineering" shows cost impact and hiring plan.

---

# PHASE 9 – ANALYTICS, INTEGRATIONS, BILLING (Weeks 71–80)

## Sprint 36 — Reporting Data Foundation (Weeks 71–72)

**Services:** reporting-service · **Modules:** 36

| Track | Tasks |
|---|---|
| Backend | Event consumers → reporting store (ClickHouse or MySQL read model), tenant-partitioned; backfill jobs; standard dashboards: headcount, growth, attrition, diversity, cost, absenteeism |

**Acceptance:** dashboards update within 1 minute of source events.

---

## Sprint 37 — Report Builder (Weeks 73–74)

| Track | Tasks |
|---|---|
| Backend/Frontend | Custom report builder (fields, filters, group, aggregate), permission-aware fields, saved reports, scheduled email delivery, CSV/Excel/PDF export, dashboard widgets, trend analysis |

**Acceptance:** HR builds custom attrition report and schedules weekly email.

---

## Sprint 38 — Integration Platform (Weeks 75–76)

**Services:** integration-service · **Modules:** 38

| Track | Tasks |
|---|---|
| Backend | API keys & OAuth clients, scoped permissions, rate limits, usage monitoring, outbound webhooks (signed, retries, dead-letter), integration logs, data import/export APIs, public API docs portal |

**Acceptance:** external system receives signed `EmployeeJoined` webhook.

---

## Sprint 39 — Connectors (Weeks 77–78)

| Track | Tasks |
|---|---|
| Backend | Banking, accounting (Tally/Zoho/QuickBooks), Google Workspace & Microsoft 365 (user provisioning), calendar sync, e-signature, job portals (Naukri/LinkedIn), WhatsApp/SMS providers, biometric device SDKs |

**Acceptance:** new joiner auto-provisioned in Google Workspace / M365.

---

## Sprint 40 — Automated Billing, Hardening, Full Release (Weeks 79–80) → **Release 7**

**Modules:** 01 (billing), 39, 40 (full)

| Track | Tasks |
|---|---|
| Platform | Payment gateway (Razorpay/Stripe), auto-renewal, prorated upgrade/downgrade, usage-based pricing, dunning/retries, GST invoices; platform health dashboard in product; storage quota enforcement; tenant data export & deletion (DPDP) |
| Security | Suspicious activity detection, security incident workflow, data export/deletion audit, vulnerability monitoring, security reports |
| Admin | Backup verification, data retention policies, data recovery tooling |
| QA/DevOps | Full regression, DR drill (restore to new region), final pen test, performance test at 50,000 employees |

**Acceptance:** tenant upgrades plan with prorated charge; DR restore within RTO/RPO targets.

**Full 40-Module Release** 🚀

---

## Module → Sprint coverage

| Module | Sprint(s) | Module | Sprint(s) |
|---|---|---|---|
| 01 Platform | 1 (design), 3, 7, 15, 40 | 21 Succession | 23 |
| 02 Organization | 4 | 22 Internal Mobility | 23 |
| 03 Auth & Access | 2, 3 | 23 Engagement | 23 |
| 04 Recruitment | 16–18 | 24 ESS | 7, then every module |
| 05 Onboarding | 19 | 25 MSS | 7, then every module |
| 06 Core HR | 5, 6 | 26 Helpdesk & Workflow | 6 (engine), 29 |
| 07 Position | 4 | 27 ER Cases | 30 |
| 08 Contingent | 33 | 28 Documents | 7 |
| 09 Attendance | 8, 10 | 29 Assets | 27 |
| 10 Leave | 9 | 30 Safety | 31 |
| 11 Scheduling | 10 | 31 Knowledge | 31 |
| 12 Workforce Planning | 35 | 32 Compliance | 13, 32 |
| 13 Projects | 28 | 33 Global Mobility | 34 |
| 14 Payroll | 11–14 | 34 Industrial Relations | 34 |
| 15 Compensation | 26 | 35 Exit | 15, 35 |
| 16 Benefits | 25 | 36 Reports & BI | 15 (basic), 36, 37 |
| 17 Loans | 25 | 37 Notifications | 7 |
| 18 Expense | 24 | 38 Integrations | 10 (biometric), 38, 39 |
| 19 Performance | 20, 21 | 39 System Config | 3, 6, 40 |
| 20 Learning | 22 | 40 Security & Audit | 2, 3, 7, 40 |

## Top risks

| Risk | Mitigation |
|---|---|
| Payroll errors | Domain expert, golden suite in CI, 2-month parallel run |
| Cross-tenant data leak | Hibernate filter + statement guard + composite tenant keys + isolation tests in every service |
| Too many services early | Start with ~8; split later |
| Event loss / inconsistency | Outbox, idempotent consumers, nightly reconciliation |
| Scope creep | FRD sign-off before sprint; configurability limits defined |
| Statutory changes | Versioned rule tables, not code |
| Team ramp-up on microservices | Shared libs + service template + ArchUnit enforce patterns |
