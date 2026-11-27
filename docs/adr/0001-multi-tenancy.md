# ADR 0001 — Multi-tenancy: shared schema + `tenant_id` + Postgres RLS

**Status:** Proposed · **Date:** 2026-11-27

## Context
HRMS holds highly sensitive data (salaries, IDs, bank details, disciplinary cases). Tenants range from 10-person startups to 50,000-employee enterprises. We need strong isolation without the cost of one database per tenant.

Options:
1. Database per tenant: strongest isolation, highest cost and operational effort (migrations × N tenants).
2. Schema per tenant: medium isolation; connection pools and migrations grow with tenants.
3. Shared schema with `tenant_id`: cheapest, but relies on every query filtering correctly.

## Decision
Use **option 3 with two independent enforcement layers**:

1. **Application layer:** every tenant-owned entity has a `tenant_id` column annotated with Hibernate 6 `@TenantId`; Hibernate adds the filter to every query automatically. `TenantContext` is populated from the JWT (`tenant_id` claim) by a filter in `common-tenant`.
2. **Database layer:** Postgres **Row-Level Security** on every tenant-owned table:
   ```sql
   ALTER TABLE employee ENABLE ROW LEVEL SECURITY;
   ALTER TABLE employee FORCE ROW LEVEL SECURITY;
   CREATE POLICY tenant_isolation ON employee
     USING (tenant_id = current_setting('app.tenant_id')::uuid)
     WITH CHECK (tenant_id = current_setting('app.tenant_id')::uuid);
   ```
   The service sets `SET LOCAL app.tenant_id = ?` at the start of every transaction. The application DB role is **not** the table owner and has no `BYPASSRLS`.
3. **Messaging:** `tenant_id` travels in a Kafka header; consumers restore `TenantContext` before processing.
4. **Cache/search/files:** Redis keys prefixed `t:{tenantId}:`, OpenSearch documents carry `tenantId` with a mandatory filter, S3 objects under `tenants/{tenantId}/`.
5. **Platform tables** (tenant, plan, subscription) are not tenant-scoped and live only in platform-service.

An enterprise tier may later get a **dedicated database** using the same schema (routing by tenant), with no code changes.

## Consequences
- ✅ Low cost, single migration per service, easy cross-tenant platform reporting.
- ✅ A missed filter in code is still blocked by RLS.
- ⚠️ Every service must use `common-tenant`; enforced by ArchUnit and an automated isolation test in each service.
- ⚠️ Background jobs must explicitly set tenant context per tenant they process.
- ⚠️ Large tenants share resources: monitor noisy neighbours; partition big tables by `tenant_id` if needed.
