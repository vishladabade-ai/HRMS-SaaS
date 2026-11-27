# ADR 0001 — Multi-tenancy: shared schema + `tenant_id` (MySQL)

**Status:** Proposed · **Date:** 2026-11-27 · **Revised:** 2026-11-27 (database changed from PostgreSQL to MySQL 8.4)

## Context
HRMS holds highly sensitive data (salaries, IDs, bank details, disciplinary cases). Tenants range from 10-person startups to 50,000-employee enterprises. We need strong isolation without the cost of one database per tenant.

Options:
1. Database per tenant: strongest isolation, highest cost and operational effort (migrations × N tenants).
2. Schema per tenant: in MySQL a schema *is* a database, so this equals option 1.
3. Shared tables with `tenant_id`: cheapest, but relies on every query filtering correctly.

The database is **MySQL 8.4 LTS**, which has **no Row-Level Security**. Isolation therefore cannot be delegated to the database engine and must be enforced in layers we control.

## Decision
Use **option 3** with these layers:

1. **Automatic filtering (Hibernate 6 `@TenantId`).** Every tenant-owned entity extends `TenantEntity` (in `common-tenant`, Sprint 2), whose `tenant_id` is annotated with `@TenantId`. Hibernate adds `tenant_id = ?` to every HQL/Criteria query and sets it on every insert. `TenantContext` is populated from the JWT `tenant_id` claim.
2. **No escape hatches.** Native SQL and `JdbcTemplate` are forbidden on tenant tables except in classes annotated `@TenantSafeNativeQuery`, which must include `tenant_id` and get a mandatory reviewer. Enforced by ArchUnit.
3. **Statement guard (defence in depth).** A Hibernate `StatementInspector` in `common-tenant` sees every SQL statement (generated and native) on tenant tables:
   - **SELECT** without a `tenant_id` predicate → rejected (`ENFORCE`, default) or logged as `TENANT_GUARD_VIOLATION` (`LOG`).
   - **INSERT** without the `tenant_id` column → rejected/logged.
   - **Single-table UPDATE/DELETE** without a tenant predicate → **rewritten** to `WHERE (original) AND tenant_id = X'<current tenant>'`. Hibernate's own update/delete-by-id statements carry no tenant column (verified in Sprint 2), so this makes MySQL itself enforce the tenant on every write; a hand-written `DELETE … WHERE id = ?` with another tenant's id affects 0 rows (integration-tested). Writes too complex to rewrite safely (subquery, join, ORDER BY/LIMIT, several WHERE) are rejected.
   - With no tenant in context the literal is the all-zero UUID, which matches nothing.
4. **Database-level guarantees MySQL *can* give:**
   - `tenant_id` is the **first column of every primary key or a leading unique key**, and every foreign key is **composite `(tenant_id, x_id)`**, so a row can never reference another tenant's row.
   - Every index on tenant tables starts with `tenant_id` (also the main performance rule).
   - The service DB user has only DML rights on its own database; DDL runs via Flyway with a separate migration user.
5. **Automated isolation tests** in every service (`common-test`): data written as Tenant A must be invisible to Tenant B through every API; runs in CI.
6. **Messaging, cache, search, files:** `tenant_id` in a Kafka header; Redis keys prefixed `t:{tenantId}:`; OpenSearch documents carry `tenantId` with a mandatory filter; S3 objects under `tenants/{tenantId}/`.
7. **Platform tables** (tenant, plan, subscription) are not tenant-scoped and live only in platform-service's database.

An enterprise tier may later get a **dedicated MySQL database** with the same schema (connection routed by tenant), with no code changes.

## Consequences
- ✅ Low cost, one migration per service, simple cross-tenant platform reporting.
- ⚠️ Isolation depends on application discipline: layers 2, 3 and 5 are mandatory, not optional.
- ⚠️ Background jobs must explicitly set tenant context per tenant they process.
- ⚠️ Large tenants share resources: monitor noisy neighbours; partition big tables by `tenant_id` (MySQL `PARTITION BY KEY`) if needed.
