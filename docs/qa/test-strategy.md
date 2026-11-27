# Test Strategy

## Test levels

| Level | Tool | Scope | Runs |
|---|---|---|---|
| Unit | JUnit 5, Mockito / Vitest | Domain rules, calculations, components | Every build |
| Architecture | ArchUnit | Layering, no field injection, tenant rules | Every build |
| Integration | Spring Boot Test + **Testcontainers** (MySQL, Kafka, Keycloak, Redis) | Repositories, tenant filter, outbox, consumers, security | Every build |
| Contract | Spring Cloud Contract | APIs and events between services | Every build |
| API / E2E | RestAssured (API), Playwright (UI) | Business journeys across services in QA env | Nightly + before release |
| Performance | Gatling or k6 | Payroll run, attendance punches, directory search | Each phase end |
| Security | OWASP ZAP (DAST), Trivy, dependency scan, external pen test | Whole platform | CI (scans), each release (pen test) |
| Payroll golden suite | JUnit parameterized from CSV | ≥ 200 known cases signed by domain expert | Every build (from S13) |

## Mandatory tests for every service
1. **Tenant isolation:** create data as Tenant A, query as Tenant B through API → 404/empty; and a native query without `tenant_id` must be rejected by the statement guard.
2. **Permission:** each endpoint returns 403 without its permission; scope `team` cannot read outside team.
3. **Audit:** create/update/delete produce audit events with actor and diff.
4. **Idempotent consumer:** delivering the same event twice produces one side effect.
5. **Optimistic locking:** concurrent update returns 409.

## Environments
| Env | Purpose | Data |
|---|---|---|
| Local | Developer | Docker Compose, seed scripts |
| Dev | Integration of merged code | Synthetic |
| QA | Testing, E2E, demos | Synthetic, reset weekly |
| Staging | Production-like, performance, UAT | Anonymized copies only |
| Prod | Customers | Real |

**No real employee data outside production.** Test data generators produce realistic Indian names, PAN/Aadhaar-format (invalid checksum) numbers, and salaries.

## Coverage targets
- Domain/application code: ≥ 70% lines, ≥ 90% for payroll and leave calculations.
- Coverage is a signal, not a goal: reviews check that business rules have explicit tests.

## Defect severity
| Severity | Example | Fix by |
|---|---|---|
| S1 Critical | Cross-tenant data visible, wrong salary paid, data loss | Immediately, blocks release |
| S2 High | Approval stuck, leave balance wrong | Within sprint |
| S3 Medium | Filter not working, wrong label | Next sprint |
| S4 Low | Cosmetic | Backlog |
