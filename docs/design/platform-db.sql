-- =====================================================================
-- platform-service database design (MySQL 8.4, draft, Sprint 1)
-- Database: hrms_platform   User: platform_svc
-- Becomes Flyway migrations V1__*.sql in platform-service in Sprint 2.
-- Platform tables are NOT tenant-scoped: only platform-service can reach
-- this database, and only platform roles can call its APIs.
-- Conventions: UUIDs as BINARY(16), timestamps DATETIME(6) in UTC,
-- money DECIMAL, open-ended dates '9999-12-31'.
-- =====================================================================

-- ---------------------------------------------------------------- Catalog
CREATE TABLE module (
    code            VARCHAR(40)  NOT NULL,             -- CORE_HR, ATTENDANCE, PAYROLL …
    name            VARCHAR(120) NOT NULL,
    description     TEXT,
    category        VARCHAR(40)  NOT NULL,             -- FOUNDATION, LIFECYCLE, TIME, PAY, TALENT, SERVICES, COMPLIANCE, ANALYTICS
    status          VARCHAR(20)  NOT NULL DEFAULT 'AVAILABLE', -- AVAILABLE, BETA, COMING_SOON, RETIRED
    sort_order      INT          NOT NULL DEFAULT 0,
    always_included BOOLEAN      NOT NULL DEFAULT FALSE, -- e.g. ORGANIZATION, ACCESS
    PRIMARY KEY (code)
) ENGINE = InnoDB;

CREATE TABLE module_dependency (
    module_code     VARCHAR(40) NOT NULL,
    depends_on_code VARCHAR(40) NOT NULL,
    PRIMARY KEY (module_code, depends_on_code),
    CONSTRAINT fk_moddep_module  FOREIGN KEY (module_code)     REFERENCES module (code),
    CONSTRAINT fk_moddep_depends FOREIGN KEY (depends_on_code) REFERENCES module (code),
    CONSTRAINT ck_moddep_self CHECK (module_code <> depends_on_code)
) ENGINE = InnoDB;

CREATE TABLE feature (
    code        VARCHAR(80)  NOT NULL,                 -- ATTENDANCE.GEOFENCING
    module_code VARCHAR(40)  NOT NULL,
    name        VARCHAR(120) NOT NULL,
    description TEXT,
    default_on  BOOLEAN      NOT NULL DEFAULT TRUE,
    PRIMARY KEY (code),
    CONSTRAINT fk_feature_module FOREIGN KEY (module_code) REFERENCES module (code)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------- Plans
CREATE TABLE plan (
    id             BINARY(16)    NOT NULL,
    code           VARCHAR(40)   NOT NULL,             -- TRIAL, STARTER, GROWTH, ENTERPRISE
    version        INT           NOT NULL,
    name           VARCHAR(120)  NOT NULL,
    description    TEXT,
    pricing_model  VARCHAR(20)   NOT NULL,             -- PER_EMPLOYEE, FLAT
    price_amount   DECIMAL(12,2) NOT NULL,
    currency       CHAR(3)       NOT NULL DEFAULT 'INR',
    billing_period VARCHAR(10)   NOT NULL,             -- MONTHLY, ANNUAL
    is_trial       BOOLEAN       NOT NULL DEFAULT FALSE,
    trial_days     INT,
    max_employees  INT,
    max_users      INT,
    max_storage_gb INT,
    max_api_calls_per_day INT,
    status         VARCHAR(20)   NOT NULL DEFAULT 'DRAFT', -- DRAFT, PUBLISHED, RETIRED
    created_at     DATETIME(6)   NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    created_by     BINARY(16)    NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY ux_plan_code_version (code, version)
) ENGINE = InnoDB;

CREATE TABLE plan_module (
    plan_id     BINARY(16)  NOT NULL,
    module_code VARCHAR(40) NOT NULL,
    PRIMARY KEY (plan_id, module_code),
    CONSTRAINT fk_planmod_plan   FOREIGN KEY (plan_id)     REFERENCES plan (id),
    CONSTRAINT fk_planmod_module FOREIGN KEY (module_code) REFERENCES module (code)
) ENGINE = InnoDB;

CREATE TABLE plan_feature (
    plan_id      BINARY(16)  NOT NULL,
    feature_code VARCHAR(80) NOT NULL,
    enabled      BOOLEAN     NOT NULL,
    PRIMARY KEY (plan_id, feature_code),
    CONSTRAINT fk_planfeat_plan    FOREIGN KEY (plan_id)      REFERENCES plan (id),
    CONSTRAINT fk_planfeat_feature FOREIGN KEY (feature_code) REFERENCES feature (code)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------- Tenants
CREATE TABLE tenant (
    id                  BINARY(16)   NOT NULL,
    code                VARCHAR(30)  NOT NULL,          -- slug, immutable
    name                VARCHAR(200) NOT NULL,
    legal_name          VARCHAR(200),
    country             CHAR(2)      NOT NULL DEFAULT 'IN',
    region              VARCHAR(20)  NOT NULL DEFAULT 'ap-south-1',
    status              VARCHAR(20)  NOT NULL,          -- TRIAL, ACTIVE, GRACE, READ_ONLY, SUSPENDED, CLOSED
    primary_admin_email VARCHAR(254) NOT NULL,
    primary_admin_name  VARCHAR(200) NOT NULL,
    company_domain      VARCHAR(253),
    signup_source       VARCHAR(20)  NOT NULL DEFAULT 'ADMIN', -- ADMIN, SELF_SERVICE
    -- one self-service trial per company domain (MySQL has no partial indexes → generated column)
    trial_domain_key    VARCHAR(253) GENERATED ALWAYS AS
                        (CASE WHEN signup_source = 'SELF_SERVICE' THEN company_domain END) STORED,
    created_at          DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    created_by          BINARY(16),
    updated_at          DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    updated_by          BINARY(16),
    version             BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY ux_tenant_code (code),
    UNIQUE KEY ux_tenant_trial_domain (trial_domain_key),
    CONSTRAINT ck_tenant_code CHECK (REGEXP_LIKE(code, '^[a-z][a-z0-9-]{2,29}$', 'c'))
) ENGINE = InnoDB;

CREATE TABLE tenant_status_history (
    id          BINARY(16)  NOT NULL,
    tenant_id   BINARY(16)  NOT NULL,
    from_status VARCHAR(20),
    to_status   VARCHAR(20) NOT NULL,
    reason      TEXT        NOT NULL,
    changed_at  DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    changed_by  BINARY(16),                              -- NULL = system job
    PRIMARY KEY (id),
    KEY ix_tsh_tenant (tenant_id, changed_at),
    CONSTRAINT fk_tsh_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------- Subscriptions
CREATE TABLE subscription (
    id           BINARY(16)    NOT NULL,
    tenant_id    BINARY(16)    NOT NULL,
    plan_id      BINARY(16)    NOT NULL,
    status       VARCHAR(20)   NOT NULL,                -- TRIALING, ACTIVE, GRACE, EXPIRED, CANCELLED
    period_start DATE          NOT NULL,
    period_end   DATE          NOT NULL,
    seats        INT,
    price_amount DECIMAL(12,2) NOT NULL,                -- snapshot at purchase
    currency     CHAR(3)       NOT NULL,
    auto_renew   BOOLEAN       NOT NULL DEFAULT FALSE,
    -- BR-1: one current subscription per tenant (generated column replaces a partial unique index)
    current_tenant_key BINARY(16) GENERATED ALWAYS AS
                 (CASE WHEN status IN ('TRIALING', 'ACTIVE', 'GRACE') THEN tenant_id END) STORED,
    created_at   DATETIME(6)   NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    created_by   BINARY(16),
    version      BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY ux_subscription_current (current_tenant_key),
    KEY ix_subscription_tenant (tenant_id),
    CONSTRAINT fk_sub_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id),
    CONSTRAINT fk_sub_plan   FOREIGN KEY (plan_id)   REFERENCES plan (id),
    CONSTRAINT ck_sub_period CHECK (period_end > period_start)
) ENGINE = InnoDB;

-- Per-tenant overrides on top of the plan. Overlapping periods for the same
-- (tenant, kind, ref_code) are prevented in EntitlementService (ADR 0005 pattern).
CREATE TABLE entitlement_override (
    id          BINARY(16)  NOT NULL,
    tenant_id   BINARY(16)  NOT NULL,
    kind        VARCHAR(20) NOT NULL,                   -- MODULE, FEATURE, LIMIT
    ref_code    VARCHAR(80) NOT NULL,
    enabled     BOOLEAN,
    limit_value BIGINT,
    valid_from  DATE        NOT NULL,
    valid_to    DATE        NOT NULL DEFAULT '9999-12-31',
    reason      TEXT        NOT NULL,
    created_at  DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    created_by  BINARY(16)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY ux_override_start (tenant_id, kind, ref_code, valid_from),
    CONSTRAINT fk_override_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id),
    CONSTRAINT ck_override_range CHECK (valid_to > valid_from)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------- Billing (manual in S15)
CREATE TABLE invoice (
    id              BINARY(16)    NOT NULL,
    number          VARCHAR(30)   NOT NULL,             -- INV-2027-000123
    tenant_id       BINARY(16)    NOT NULL,
    subscription_id BINARY(16)    NOT NULL,
    period_start    DATE          NOT NULL,
    period_end      DATE          NOT NULL,
    subtotal        DECIMAL(14,2) NOT NULL,
    tax_amount      DECIMAL(14,2) NOT NULL,
    total           DECIMAL(14,2) NOT NULL,
    currency        CHAR(3)       NOT NULL,
    status          VARCHAR(20)   NOT NULL,             -- DRAFT, ISSUED, PAID, PARTIALLY_PAID, VOID
    issued_at       DATETIME(6),
    due_date        DATE,
    pdf_object_key  VARCHAR(500),
    created_at      DATETIME(6)   NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    PRIMARY KEY (id),
    UNIQUE KEY ux_invoice_number (number),
    KEY ix_invoice_tenant (tenant_id, period_start),
    CONSTRAINT fk_invoice_tenant FOREIGN KEY (tenant_id)       REFERENCES tenant (id),
    CONSTRAINT fk_invoice_sub    FOREIGN KEY (subscription_id) REFERENCES subscription (id)
) ENGINE = InnoDB;

CREATE TABLE invoice_line (
    id          BINARY(16)    NOT NULL,
    invoice_id  BINARY(16)    NOT NULL,
    description VARCHAR(300)  NOT NULL,
    quantity    DECIMAL(12,2) NOT NULL,
    unit_price  DECIMAL(12,2) NOT NULL,
    amount      DECIMAL(14,2) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_invline_invoice FOREIGN KEY (invoice_id) REFERENCES invoice (id)
) ENGINE = InnoDB;

CREATE TABLE payment (
    id          BINARY(16)    NOT NULL,
    invoice_id  BINARY(16)    NOT NULL,
    amount      DECIMAL(14,2) NOT NULL,
    paid_on     DATE          NOT NULL,
    method      VARCHAR(20)   NOT NULL,                 -- BANK_TRANSFER, UPI, CHEQUE, CARD, GATEWAY
    reference   VARCHAR(100),
    recorded_by BINARY(16)    NOT NULL,
    recorded_at DATETIME(6)   NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    PRIMARY KEY (id),
    CONSTRAINT fk_payment_invoice FOREIGN KEY (invoice_id) REFERENCES invoice (id),
    CONSTRAINT ck_payment_amount CHECK (amount > 0)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------- Usage
CREATE TABLE usage_snapshot (
    tenant_id        BINARY(16) NOT NULL,
    snapshot_date    DATE       NOT NULL,
    active_employees INT        NOT NULL,
    active_users     INT        NOT NULL,
    storage_bytes    BIGINT     NOT NULL,
    api_calls        BIGINT     NOT NULL,
    PRIMARY KEY (tenant_id, snapshot_date),
    CONSTRAINT fk_usage_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------- Operations
CREATE TABLE announcement (
    id            BINARY(16)   NOT NULL,
    title         VARCHAR(200) NOT NULL,
    body          TEXT         NOT NULL,
    severity      VARCHAR(20)  NOT NULL,                -- INFO, MAINTENANCE, CRITICAL
    audience      VARCHAR(20)  NOT NULL,                -- ALL, TENANTS, PLAN
    audience_refs JSON,                                 -- array of tenant ids or plan ids
    starts_at     DATETIME(6)  NOT NULL,
    ends_at       DATETIME(6),
    created_at    DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    created_by    BINARY(16)   NOT NULL,
    PRIMARY KEY (id),
    KEY ix_announcement_window (starts_at, ends_at)
) ENGINE = InnoDB;

CREATE TABLE support_access (
    id             BINARY(16)  NOT NULL,
    tenant_id      BINARY(16)  NOT NULL,
    requested_by   BINARY(16)  NOT NULL,                -- platform support user
    reason         TEXT        NOT NULL,
    scope          VARCHAR(20) NOT NULL,                -- READ_ONLY, READ_WRITE
    duration_hours INT         NOT NULL,
    status         VARCHAR(20) NOT NULL,                -- REQUESTED, APPROVED, REJECTED, ACTIVE, EXPIRED, REVOKED
    decided_by     BINARY(16),                          -- tenant admin
    decided_at     DATETIME(6),
    starts_at      DATETIME(6),
    expires_at     DATETIME(6),
    created_at     DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    PRIMARY KEY (id),
    KEY ix_support_access_tenant_status (tenant_id, status),
    CONSTRAINT fk_support_access_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id),
    CONSTRAINT ck_support_access_duration CHECK (duration_hours BETWEEN 1 AND 72)
) ENGINE = InnoDB;

CREATE TABLE support_ticket (
    id          BINARY(16)   NOT NULL,
    number      VARCHAR(20)  NOT NULL,                  -- SUP-000123
    tenant_id   BINARY(16)   NOT NULL,
    raised_by   BINARY(16)   NOT NULL,
    category    VARCHAR(40)  NOT NULL,
    priority    VARCHAR(10)  NOT NULL,                  -- LOW, MEDIUM, HIGH, URGENT
    subject     VARCHAR(200) NOT NULL,
    description TEXT         NOT NULL,
    status      VARCHAR(30)  NOT NULL,                  -- OPEN, IN_PROGRESS, WAITING_ON_CUSTOMER, RESOLVED, CLOSED
    assigned_to BINARY(16),
    created_at  DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    updated_at  DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    PRIMARY KEY (id),
    UNIQUE KEY ux_ticket_number (number),
    KEY ix_ticket_tenant_status (tenant_id, status),
    CONSTRAINT fk_ticket_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id)
) ENGINE = InnoDB;

CREATE TABLE platform_setting (
    setting_key VARCHAR(100) NOT NULL,                  -- trial.default_days, grace.days, readonly.days
    value       JSON         NOT NULL,
    updated_at  DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    updated_by  BINARY(16),
    PRIMARY KEY (setting_key)
) ENGINE = InnoDB;

-- Transactional outbox (ADR 0003); same shape in every service
CREATE TABLE outbox (
    id             BINARY(16)   NOT NULL,
    aggregate_type VARCHAR(60)  NOT NULL,
    aggregate_id   BINARY(16)   NOT NULL,
    event_type     VARCHAR(120) NOT NULL,
    tenant_id      BINARY(16),
    payload        JSON         NOT NULL,
    created_at     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    published_at   DATETIME(6),
    PRIMARY KEY (id),
    KEY ix_outbox_unpublished (published_at, created_at)
) ENGINE = InnoDB;
