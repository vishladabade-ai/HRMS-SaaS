-- =====================================================================
-- Standard table template (MySQL 8.4). Copy into a service's Flyway
-- migration (src/main/resources/db/migration/V<n>__<description>.sql)
-- and replace `example` with the table name.
--
-- Matches: TenantAuditedEntity (common-audit) + ADR 0001 / 0005 / 0007.
-- For platform-level (non-tenant) tables use AuditedEntity: drop
-- tenant_id and make the primary key (id).
-- =====================================================================

CREATE TABLE example (
    tenant_id   BINARY(16)   NOT NULL,          -- TenantAuditedEntity: set by Hibernate @TenantId
    id          BINARY(16)   NOT NULL,          -- UUIDv7, assigned in the application

    -- business columns ------------------------------------------------
    code        VARCHAR(40)  NOT NULL,
    name        VARCHAR(200) NOT NULL,
    status      VARCHAR(20)  NOT NULL,
    -- other_id BINARY(16)   NULL,              -- reference to another tenant table

    -- audit columns (AuditedEntity) -----------------------------------
    created_at  DATETIME(6)  NOT NULL,          -- UTC
    created_by  BINARY(16)   NOT NULL,          -- actor; 00000000-0000-0000-0000-000000000001 = SYSTEM
    updated_at  DATETIME(6)  NOT NULL,
    updated_by  BINARY(16)   NOT NULL,
    version     BIGINT       NOT NULL,          -- optimistic locking
    deleted_at  DATETIME(6)  NULL,              -- soft delete (@SoftDeletable entities)

    PRIMARY KEY (tenant_id, id),
    UNIQUE KEY ux_example_id (id),              -- lets single-column FKs/lookups by id stay fast
    UNIQUE KEY ux_example_code (tenant_id, code),
    KEY ix_example_status (tenant_id, status)   -- every index starts with tenant_id
    -- , CONSTRAINT fk_example_other FOREIGN KEY (tenant_id, other_id)
    --       REFERENCES other (tenant_id, id)  -- composite FK: no cross-tenant references possible
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
