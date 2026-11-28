# platform-libs

Shared libraries used by every HRMS service. Each is a Spring Boot auto-configuration: add the
dependency and it switches on.

| Module | Status | Purpose |
|---|---|---|
| `common-web` | ✅ S2-01 | `ApiResponse<T>`, `ApiErrorResponse`, `HrmsException` types, global exception handler, `PageQuery` + `@QuerySpec` (paging/sort/filter whitelist), `Money`, correlation id |
| `common-tenant` | ✅ S2-02 | `TenantContext`, `TenantFilter` (`X-Tenant-Id`), `TenantEntity` (Hibernate `@TenantId`), SQL tenant guard (rejects unscoped reads, auto-scopes writes), tenant-aware async |
| `common-security` | ✅ S2-03 | Every endpoint needs a valid JWT (ADR 0009): `HrmsPrincipal`, `@RequiresPermission` (`platform.*` only for platform users), 401/403 in the standard envelope, tenant/user header must match the token, actor = token subject. Tests: `@Import(TestJwtConfiguration.class)` + `TestJwt` (common-test) |
| `common-audit` | ✅ S2-04 | `AuditedEntity` / `TenantAuditedEntity` (UUIDv7 id, created/updated at+by, `version`, `deleted_at`), `@SoftDeletable`, `@Sensitive` masking, field-level `AuditEvent`s, `ActorContext` (`X-User-Id` until security) — audit events stored via the outbox as `audit.entity.changed.v1` |
| `common-events` | ✅ S2-05 | `EventPublisher` (transactional outbox in MySQL), `EventHandler` (in-service delivery as the event's tenant, exactly-once per handler, backoff retries, DEAD letters), `SKIP LOCKED` multi-instance safe. Needs `events-schema.sql` in the service's Flyway migrations + HTTP push between services (`hrms.events.http.*`, HMAC-signed `POST /internal/events`) |
| `common-test` | ✅ S2-06 | `@HrmsIntegrationTest` (real MySQL, own database per suite, skipped if none), `HrmsArchitectureRules`, `HrmsTenantArchitectureRules` (native SQL only with `@TenantSafeNativeQuery`), `TestIds`. Use with `<scope>test</scope>` |

## Using them in a service

```xml
<dependency>
    <groupId>com.hrms</groupId>
    <artifactId>common-tenant</artifactId>   <!-- brings common-web -->
    <version>${project.version}</version>
</dependency>
```

```java
@Entity
@Table(name = "employee")
public class Employee extends TenantEntity { ... }          // tenant_id handled for you

@GetMapping
public ApiResponse<List<EmployeeDto>> list(
        @QuerySpec(sortable = {"lastName"}, filterable = {"status"}, defaultSort = "lastName,asc")
        PageQuery query) { ... }

throw NotFoundException.of("Employee");                     // → 404 EMPLOYEE_NOT_FOUND
```

With common-audit, extend `TenantAuditedEntity` instead of `TenantEntity` (see `docs/design/table-template.sql`)
and never add your own `@EnableJpaAuditing`.

Settings: `hrms.web.default-page-size` (20), `hrms.web.max-page-size` (200),
`hrms.tenant.mode` (`REQUIRED`|`OPTIONAL`), `hrms.tenant.public-paths`, `hrms.tenant.guard-mode`
(`ENFORCE`|`LOG`|`OFF`).

## Running the MySQL integration tests

Annotate with `@HrmsIntegrationTest(properties = "hrms.test.database=hrms_<module>_test")`. The MySQL
source is, in order: `HRMS_TEST_DB_URL`/`HRMS_TEST_DB_USER`/`HRMS_TEST_DB_PASSWORD` (an existing server;
the user needs CREATE DATABASE), then Testcontainers if Docker is available (CI), otherwise the test is
skipped. Each suite gets its own database, created on demand, never a service's real dev database.

Locally (portable MySQL in `.tools`):

```bash
export HRMS_TEST_DB_URL="jdbc:mysql://127.0.0.1:3306/hrms_libtest?sslMode=DISABLED&allowPublicKeyRetrieval=true&connectionTimeZone=UTC"
export HRMS_TEST_DB_USER=root HRMS_TEST_DB_PASSWORD=root_local
./mvnw verify
```

In every tenant service also add the isolation test: `TenantIsolationCheck.assertOnlyVisibleTo(tenantA, tenantB, () -> repo.findById(id))`.
