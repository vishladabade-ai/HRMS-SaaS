-- identity-service: user accounts, roles, permissions (FRD 03, ADR 0009).
-- user_account is NOT tenant-scoped on purpose: login looks a user up by email across all tenants.
-- Tenant-facing queries must always filter by tenant_id explicitly (UserAccountRepository).

CREATE TABLE user_account (
    id              BINARY(16)   NOT NULL,
    tenant_id       BINARY(16)   NULL,                  -- NULL for platform users
    user_type       VARCHAR(10)  NOT NULL,              -- TENANT, PLATFORM
    email           VARCHAR(254) NOT NULL,              -- login name, stored lower-case
    name            VARCHAR(200) NOT NULL,
    password_hash   VARCHAR(100) NULL,                  -- {bcrypt}…; NULL until the invite is accepted
    status          VARCHAR(12)  NOT NULL,              -- INVITED, ACTIVE, DISABLED
    failed_attempts INT          NOT NULL DEFAULT 0,
    locked_until    DATETIME(6)  NULL,
    employee_id     BINARY(16)   NULL,
    last_login_at   DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    created_by      BINARY(16)   NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    updated_by      BINARY(16)   NOT NULL,
    version         BIGINT       NOT NULL,
    deleted_at      DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY ux_user_email (email),
    KEY ix_user_tenant (tenant_id, status),
    CONSTRAINT ck_user_type_tenant CHECK (
        (user_type = 'PLATFORM' AND tenant_id IS NULL) OR (user_type = 'TENANT' AND tenant_id IS NOT NULL)),
    CONSTRAINT ck_user_status CHECK (status IN ('INVITED', 'ACTIVE', 'DISABLED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE role (
    id          BINARY(16)   NOT NULL,
    tenant_id   BINARY(16)   NULL,                      -- NULL for platform roles
    code        VARCHAR(60)  NOT NULL,                  -- ORG_ADMIN, PRODUCT_OWNER, …
    name        VARCHAR(120) NOT NULL,
    description VARCHAR(500) NULL,
    system_role BOOLEAN      NOT NULL DEFAULT FALSE,    -- created from a template; not deletable
    -- one code per tenant, and per platform (NULL tenant): MySQL UNIQUE ignores NULLs, so use a key column
    tenant_key  BINARY(16) GENERATED ALWAYS AS (COALESCE(tenant_id, 0x00000000000000000000000000000000)) STORED,
    created_at  DATETIME(6)  NOT NULL,
    created_by  BINARY(16)   NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    updated_by  BINARY(16)   NOT NULL,
    version     BIGINT       NOT NULL,
    deleted_at  DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY ux_role_code (tenant_key, code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE role_permission (
    role_id    BINARY(16)   NOT NULL,
    permission VARCHAR(100) NOT NULL,                   -- corehr.employee.view
    PRIMARY KEY (role_id, permission),
    CONSTRAINT fk_role_permission_role FOREIGN KEY (role_id) REFERENCES role (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE user_account_role (
    user_id BINARY(16) NOT NULL,
    role_id BINARY(16) NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_uar_user FOREIGN KEY (user_id) REFERENCES user_account (id) ON DELETE CASCADE,
    CONSTRAINT fk_uar_role FOREIGN KEY (role_id) REFERENCES role (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
