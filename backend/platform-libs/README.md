# platform-libs

Shared libraries used by every HRMS service. Built in **Sprint 2**.

| Module | Purpose |
|---|---|
| `common-web` | `ApiResponse<T>`, `ApiError`, global exception handler, paging/sort/filter parsing |
| `common-tenant` | `TenantContext`, tenant filter, Hibernate `@TenantId`, tenant statement guard, Kafka tenant headers |
| `common-security` | JWT → `HrmsPrincipal`, `@RequiresPermission`, method security |
| `common-audit` | `BaseEntity` (audit fields, version, soft delete), change-diff audit events |
| `common-events` | Event envelope, transactional outbox + relay, idempotent consumer |
| `common-test` | Testcontainers base classes, tenant-isolation assertions, shared ArchUnit rules |

When created, add `<module>platform-libs</module>` to `backend/pom.xml`.
