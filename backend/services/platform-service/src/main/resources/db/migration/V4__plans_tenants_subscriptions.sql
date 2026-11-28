-- Module 01 Platform: plans, tenants, subscriptions (FRD 01 §3.1–3.2, docs/design/platform-db.sql).
-- Platform tables: NOT tenant-scoped (only Product Owner / Platform Support reach them).

CREATE TABLE plan (
    id                    BINARY(16)    NOT NULL,
    code                  VARCHAR(40)   NOT NULL,      -- TRIAL, STARTER, GROWTH, ENTERPRISE
    plan_version          INT           NOT NULL,      -- business version of the plan (not the row lock version)
    name                  VARCHAR(120)  NOT NULL,
    description           VARCHAR(500)  NULL,
    pricing_model         VARCHAR(20)   NOT NULL,      -- PER_EMPLOYEE, FLAT
    price_amount          DECIMAL(12,2) NOT NULL,
    currency              CHAR(3)       NOT NULL,
    billing_period        VARCHAR(10)   NOT NULL,      -- MONTHLY, ANNUAL
    trial                 BOOLEAN       NOT NULL DEFAULT FALSE,
    trial_days            INT           NULL,
    max_employees         INT           NULL,          -- NULL = unlimited
    max_users             INT           NULL,
    max_storage_gb        INT           NULL,
    status                VARCHAR(12)   NOT NULL,      -- DRAFT, PUBLISHED, RETIRED
    created_at            DATETIME(6)   NOT NULL,
    created_by            BINARY(16)    NOT NULL,
    updated_at            DATETIME(6)   NOT NULL,
    updated_by            BINARY(16)    NOT NULL,
    version               BIGINT        NOT NULL,
    deleted_at            DATETIME(6)   NULL,
    PRIMARY KEY (id),
    UNIQUE KEY ux_plan_code_version (code, plan_version),
    KEY ix_plan_status (status, code),
    CONSTRAINT ck_plan_code CHECK (REGEXP_LIKE(code, '^[A-Z][A-Z0-9_]{1,39}$', 'c')),
    CONSTRAINT ck_plan_price CHECK (price_amount >= 0),
    CONSTRAINT ck_plan_trial CHECK ((trial = FALSE AND trial_days IS NULL) OR (trial = TRUE AND trial_days BETWEEN 1 AND 90)),
    CONSTRAINT ck_plan_pricing CHECK (pricing_model IN ('PER_EMPLOYEE', 'FLAT')),
    CONSTRAINT ck_plan_period CHECK (billing_period IN ('MONTHLY', 'ANNUAL')),
    CONSTRAINT ck_plan_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'RETIRED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE plan_module (
    plan_id     BINARY(16)  NOT NULL,
    module_code VARCHAR(40) NOT NULL,
    PRIMARY KEY (plan_id, module_code),
    CONSTRAINT fk_plan_module_plan   FOREIGN KEY (plan_id)     REFERENCES plan (id),
    CONSTRAINT fk_plan_module_module FOREIGN KEY (module_code) REFERENCES module (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE tenant (
    id                  BINARY(16)   NOT NULL,
    code                VARCHAR(30)  NOT NULL,         -- slug, immutable (PLT-007)
    name                VARCHAR(200) NOT NULL,
    legal_name          VARCHAR(200) NULL,
    country             CHAR(2)      NOT NULL,
    region              VARCHAR(20)  NOT NULL,
    status              VARCHAR(12)  NOT NULL,         -- TRIAL, ACTIVE, GRACE, READ_ONLY, SUSPENDED, CLOSED
    primary_admin_email VARCHAR(254) NOT NULL,
    primary_admin_name  VARCHAR(200) NOT NULL,
    company_domain      VARCHAR(253) NULL,
    signup_source       VARCHAR(20)  NOT NULL,         -- ADMIN, SELF_SERVICE
    created_at          DATETIME(6)  NOT NULL,
    created_by          BINARY(16)   NOT NULL,
    updated_at          DATETIME(6)  NOT NULL,
    updated_by          BINARY(16)   NOT NULL,
    version             BIGINT       NOT NULL,
    deleted_at          DATETIME(6)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY ux_tenant_code (code),
    KEY ix_tenant_status (status, created_at),
    KEY ix_tenant_name (name),
    CONSTRAINT ck_tenant_code CHECK (REGEXP_LIKE(code, '^[a-z][a-z0-9-]{2,29}$', 'c')),
    CONSTRAINT ck_tenant_status CHECK (status IN ('TRIAL', 'ACTIVE', 'GRACE', 'READ_ONLY', 'SUSPENDED', 'CLOSED')),
    CONSTRAINT ck_tenant_source CHECK (signup_source IN ('ADMIN', 'SELF_SERVICE'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Every status change, with who and why (PLT-004): append-only.
CREATE TABLE tenant_status_history (
    id          BINARY(16)   NOT NULL,
    tenant_id   BINARY(16)   NOT NULL,
    from_status VARCHAR(12)  NULL,
    to_status   VARCHAR(12)  NOT NULL,
    reason      VARCHAR(500) NOT NULL,
    changed_at  DATETIME(6)  NOT NULL,
    changed_by  BINARY(16)   NOT NULL,
    PRIMARY KEY (id),
    KEY ix_tsh_tenant (tenant_id, changed_at),
    CONSTRAINT fk_tsh_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE subscription (
    id                 BINARY(16)    NOT NULL,
    tenant_id          BINARY(16)    NOT NULL,
    plan_id            BINARY(16)    NOT NULL,
    status             VARCHAR(12)   NOT NULL,         -- TRIALING, ACTIVE, GRACE, EXPIRED, CANCELLED
    period_start       DATE          NOT NULL,
    period_end         DATE          NOT NULL,         -- exclusive
    seats              INT           NULL,
    price_amount       DECIMAL(12,2) NOT NULL,         -- snapshot at purchase
    currency           CHAR(3)       NOT NULL,
    -- BR-1: one current subscription per tenant (MySQL has no partial unique index → generated key)
    current_tenant_key BINARY(16) GENERATED ALWAYS AS
                       (CASE WHEN status IN ('TRIALING', 'ACTIVE', 'GRACE') THEN tenant_id END) STORED,
    created_at         DATETIME(6)   NOT NULL,
    created_by         BINARY(16)    NOT NULL,
    updated_at         DATETIME(6)   NOT NULL,
    updated_by         BINARY(16)    NOT NULL,
    version            BIGINT        NOT NULL,
    deleted_at         DATETIME(6)   NULL,
    PRIMARY KEY (id),
    UNIQUE KEY ux_subscription_current (current_tenant_key),
    KEY ix_subscription_tenant (tenant_id, period_start),
    KEY ix_subscription_expiry (status, period_end),
    CONSTRAINT fk_subscription_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id),
    CONSTRAINT fk_subscription_plan   FOREIGN KEY (plan_id)   REFERENCES plan (id),
    CONSTRAINT ck_subscription_period CHECK (period_end > period_start),
    CONSTRAINT ck_subscription_status CHECK (status IN ('TRIALING', 'ACTIVE', 'GRACE', 'EXPIRED', 'CANCELLED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
