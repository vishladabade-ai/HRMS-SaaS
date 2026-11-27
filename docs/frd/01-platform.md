# FRD 01 — Platform & SaaS Management

**Owner service:** platform-service · **Users:** Product Owner, Platform Support · **Build:** S3 (core), S7 (ops), S15 (commercial), S40 (billing automation)

## 1. Purpose
Run HRMS as a multi-tenant SaaS: onboard organizations, sell plans, switch modules and features on/off per tenant, support tenants and monitor the platform.

## 2. Actors
| Actor | Description |
|---|---|
| Product Owner | Full control of platform; no access to tenant HR data by default |
| Platform Support | Read-only platform view; can request time-boxed access to a tenant |
| Tenant Admin | Organization Admin of a tenant; sees own subscription, raises support tickets, approves support access |
| System | Scheduled jobs (trial expiry, renewals) |

## 3. Functional requirements

### 3.1 Tenant management (S3)
| ID | Requirement |
|---|---|
| PLT-001 | Product Owner creates a tenant with: name, unique code (slug, 3–30 chars, used in subdomain), country, primary admin name + email, plan, region. |
| PLT-002 | Self sign-up (S15): prospect fills a public form → tenant created in `TRIAL` with the default trial plan after email verification. |
| PLT-003 | On creation, platform-service publishes `platform.tenant.created.v1`; identity-service creates the Keycloak organization and invites the admin; config-service seeds default settings. |
| PLT-004 | Tenant statuses: `TRIAL → ACTIVE → GRACE → READ_ONLY → SUSPENDED → CLOSED`. Product Owner can suspend/reactivate with a mandatory reason. |
| PLT-005 | Suspended tenant: all logins blocked except Tenant Admin, who sees a "subscription suspended" page. READ_ONLY: logins allowed, all writes return 403 `TENANT_READ_ONLY`. |
| PLT-006 | Tenant detail shows: profile, plan, modules, usage (employees, users, storage), admins, status history, invoices. |
| PLT-007 | Tenant code and ID are immutable after creation. |

### 3.2 Plans, catalog and entitlements (S3)
| ID | Requirement |
|---|---|
| PLT-010 | Module catalog lists all 40 modules with: code, name, description, dependencies (e.g., `PAYROLL` requires `CORE_HR`), status (`AVAILABLE`, `BETA`, `COMING_SOON`). |
| PLT-011 | Feature catalog: features within a module that can be toggled (e.g., `ATTENDANCE.GEOFENCING`, `LEAVE.ENCASHMENT`). |
| PLT-012 | Plan = set of modules + features + limits (max employees, max users, storage GB, API calls/day) + price (per employee per month, or flat) + billing period. |
| PLT-013 | Plans are versioned; changing a plan affects new subscriptions only unless "apply to existing" is chosen. |
| PLT-014 | Tenant entitlements = plan + per-tenant overrides (add-on module, extra feature, custom limit, expiry date of override). |
| PLT-015 | Enabling a module whose dependency is missing is rejected with the missing dependency listed. |
| PLT-016 | Any entitlement change publishes `platform.entitlements.changed.v1`; gateway cache refreshes within 60 s. |
| PLT-017 | `GET /api/v1/platform/tenants/{id}/entitlements` returns effective modules, features and limits (internal API used by gateway and services). |

### 3.3 Platform operations (S7)
| ID | Requirement |
|---|---|
| PLT-020 | Global audit log search across tenants (Product Owner only): tenant, actor, action, entity, date range. |
| PLT-021 | Platform announcements: title, body, severity (INFO, MAINTENANCE, CRITICAL), audience (all tenants, selected tenants, by plan), schedule window. Shown as banner + notification to tenant admins. |
| PLT-022 | Support access: Platform Support requests access to a tenant with reason, scope (read-only / read-write), duration (max 72 h). Tenant Admin approves/rejects. Access auto-expires. Every action during the session is audited with the support user's identity and the request ID. |
| PLT-023 | Tenant Admin can see all past and active support access sessions and revoke any active one. |

### 3.4 Commercial (S15)
| ID | Requirement |
|---|---|
| PLT-030 | Free trial: configurable length (default 14 days), trial plan, one trial per company domain. Reminder emails at T-7, T-3, T-1. |
| PLT-031 | Subscription: plan, start date, billing period (monthly/annual), seats (employees), price, status. |
| PLT-032 | Expiry rules: at end date without renewal → `GRACE` (configurable, default 7 days) → `READ_ONLY` (default 15 days) → `SUSPENDED`. Data retained 90 days after suspension, then tenant may be `CLOSED` after export offer. |
| PLT-033 | Manual invoice: generated per period from subscription (seats × price, add-ons, GST 18%), numbered `INV-{YYYY}-{seq}`, PDF. Payment recorded manually (date, amount, method, reference). |
| PLT-034 | Usage tracking (daily snapshot): active employees, active users, storage bytes, API calls. Alerts at 80% and 100% of limits. Over-limit behaviour configurable: warn only (default) or block new employee creation. |
| PLT-035 | Tenant support tickets: Tenant Admin raises ticket (category, priority, description, attachments); Platform Support responds; statuses `OPEN, IN_PROGRESS, WAITING_ON_CUSTOMER, RESOLVED, CLOSED`. |
| PLT-036 | Platform dashboard: tenants by status, new tenants this month, trials ending in 7 days, MRR, ARR, subscriptions expiring in 30 days, top tenants by employees. |

### 3.5 Billing automation (S40)
Payment gateway (Razorpay/Stripe), auto-renew, prorated upgrade/downgrade, dunning, usage-based billing, storage quota enforcement, tenant data export and deletion (DPDP).

## 4. Business rules
- BR-1: A tenant always has exactly one current subscription.
- BR-2: Downgrading a plan that removes a module in use requires confirmation; data is kept but the module becomes inaccessible.
- BR-3: Platform users never see tenant HR data unless an approved support session is active.
- BR-4: Tenant deletion is a two-step process (mark `CLOSED`, then purge after retention) and requires Product Owner + second approver.

## 5. Screens (Platform Owner console)

```
┌─ HRMS Platform ───────────────────────────────────────────── [PO ▾] ┐
│ Dashboard | Tenants | Plans | Catalog | Subscriptions | Support |  │
│ Announcements | Audit | Settings                                    │
├─────────────────────────────────────────────────────────────────────┤
│ DASHBOARD                                                           │
│ ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐   │
│ │ Tenants  │ │ Active   │ │ Trials   │ │ MRR      │ │ Expiring │   │
│ │   128    │ │   97     │ │ 21 (6⚠)  │ │ ₹18.4L   │ │ 9 / 30d  │   │
│ └──────────┘ └──────────┘ └──────────┘ └──────────┘ └──────────┘   │
│ New tenants (12 months)  ▁▂▃▃▅▆▆▇█        Trials ending this week   │
│                                          • Acme Pvt Ltd    2 days   │
│                                          • Zeta Foods      5 days   │
└─────────────────────────────────────────────────────────────────────┘

┌─ Tenants ───────────────────────────────────────── [+ New tenant] ──┐
│ 🔍 Search…   Status [All ▾]  Plan [All ▾]                            │
│ Code      Name             Plan        Status    Employees  Since   │
│ acme      Acme Pvt Ltd     Growth      ACTIVE    1,240      Jan 26  │
│ zeta      Zeta Foods       Trial       TRIAL        38      Nov 26  │
│ …                                                     ‹ 1 2 3 › │
└─────────────────────────────────────────────────────────────────────┘

┌─ Tenant: Acme Pvt Ltd (acme) ─────── [Suspend] [Extend trial] ──────┐
│ Overview | Modules & features | Usage | Subscription | Admins |     │
│ Support access | History                                           │
│ Plan: Growth (v3)     Status: ACTIVE   Renews: 01 Apr 2027          │
│ Usage: Employees 1,240 / 1,500 ███████░  Storage 42 / 100 GB ████░  │
│ Modules: ✔ Core HR ✔ Attendance ✔ Leave ✔ Payroll ✖ Recruitment(+) │
└─────────────────────────────────────────────────────────────────────┘

┌─ Plan editor: Growth ──────────────────────────────────────────────┐
│ Name [Growth]  Price [₹ 120] per employee / month   Period [Monthly]│
│ Limits: Employees [1500] Users [1600] Storage [100 GB] API [50k/d]  │
│ Modules            Features                                         │
│ ☑ Core HR          ☑ Custom fields  ☑ Bulk import                   │
│ ☑ Attendance       ☑ Geofencing     ☐ Biometric                     │
│ ☑ Payroll (needs Core HR ✔)                                         │
│                                        [Save as new version]        │
└─────────────────────────────────────────────────────────────────────┘
```

## 6. APIs (summary)
| Method | Path | Permission |
|---|---|---|
| GET/POST | `/api/v1/platform/tenants` | `platform.tenant.view/create` |
| GET/PATCH | `/api/v1/platform/tenants/{id}` | `platform.tenant.view/update` |
| POST | `/api/v1/platform/tenants/{id}/actions/{suspend\|reactivate\|extend-trial}` | `platform.tenant.suspend` |
| GET/PUT | `/api/v1/platform/tenants/{id}/entitlements` | `platform.plan.configure` (internal GET for gateway) |
| CRUD | `/api/v1/platform/plans`, `/modules`, `/features` | `platform.plan.configure` |
| GET/POST | `/api/v1/platform/subscriptions`, `/invoices`, `/payments` | `platform.subscription.*` |
| CRUD | `/api/v1/platform/announcements` | `platform.announcement.create` |
| POST | `/api/v1/platform/support-access` (request), `/{id}/actions/approve` (tenant admin) | `platform.support.access_request` |
| GET | `/api/v1/platform/dashboard` | `platform.tenant.view` |

## 7. Events published
`platform.tenant.created.v1`, `platform.tenant.status-changed.v1`, `platform.entitlements.changed.v1`, `platform.subscription.changed.v1`, `platform.announcement.published.v1`, `platform.support-access.granted.v1`, `platform.support-access.ended.v1`

## 8. Non-functional
- Entitlement check latency < 5 ms at gateway (Redis cache).
- Tenant creation end-to-end (Keycloak + config seed + invite email) < 30 s.
- All platform actions audited.

## 9. Data model
See [../design/platform-db.sql](../design/platform-db.sql).

## 10. Open questions
1. Pricing: per employee/month, tiered flat, or both? (affects PLT-012, invoice logic)
2. Do we offer tenant subdomains (`acme.hrms.app`) from day one, or a single URL with tenant chosen at login?
3. GST invoicing: which legal entity issues invoices; do we need e-invoicing (IRN) at our turnover?
4. Trial: credit card required or not?
