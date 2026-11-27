# ADR 0006 — Service boundaries

**Status:** Proposed · **Date:** 2026-11-27

## Decision
Group the 40 product modules into services by business area. A module is a **package inside a service**, not a deployable.

| Service | Modules | Built from |
|---|---|---|
| gateway | edge routing, JWT, rate limit, entitlement check | S2 |
| platform-service | 01 | S3 |
| identity-service (+ Keycloak) | 03 | S3 |
| config-service | 39 | S3 |
| audit-service | 40 | S3 |
| organization-service | 02, 07, 12 | S4 |
| core-hr-service | 06, 05, 08, 22, 33, 35 | S5 |
| workflow-service | approval engine (from 26) | S6 |
| document-service | 28 | S7 |
| notification-service | 37 | S7 |
| bff | ESS/MSS aggregation (24, 25) | S7 |
| time-service | 09, 10, 11 | S8 |
| payroll-service | 14, 15, 17, 32 | S11 |
| recruitment-service | 04 | S16 |
| talent-service | 19, 20, 21, 23 | S20 |
| benefits-expense-service | 16, 18 | S24 |
| asset-service | 29 | S27 |
| project-service | 13 | S28 |
| servicedesk-service | 26 (tickets), 30, 31, 34 | S29 |
| case-service | 27 (separate DB, restricted) | S30 |
| reporting-service | 36 | S36 |
| integration-service | 38 | S10 (biometric), S38 |

**Single owner rule** for features that appeared in several modules:

| Feature | Owner | Others |
|---|---|---|
| Approval workflows | workflow-service | all services call it |
| Letters & documents | document-service | onboarding, exit, compensation request generation |
| Timesheets | project-service | ESS/MSS display |
| Shifts & roster | time-service (scheduling package) | attendance consumes |
| Statutory calculation | payroll-service | compliance package files returns |
| Gratuity rule | payroll-service (compliance) | exit uses it |
| Asset clearance | asset-service | exit saga calls it |
| Policies | servicedesk-service (knowledge) | onboarding requests acknowledgement |
| Announcements | talent-service (engagement) | notification-service delivers |
| Custom fields | config-service (definitions) | each service stores values |
| Login history | audit-service | identity emits events |

**Split criteria** (when a package becomes its own service): different scaling profile, different security boundary, independent release cadence, or a team owning it alone.

## Consequences
- ✅ ~8 services at MVP instead of 40; manageable for a team of 10.
- ⚠️ Package boundaries inside a service are enforced with ArchUnit / Spring Modulith so later splits stay cheap.
