-- =====================================================================
-- platform-service database design (draft, Sprint 1)
-- Becomes Flyway migrations V1__*.sql in platform-service in Sprint 2.
-- Platform tables are NOT tenant-scoped (no RLS): only platform-service
-- can reach this database, and only platform roles can call its APIs.
-- =====================================================================

CREATE EXTENSION IF NOT EXISTS btree_gist;

-- ---------------------------------------------------------------- Catalog
CREATE TABLE module (
    code            varchar(40)  PRIMARY KEY,           -- CORE_HR, ATTENDANCE, PAYROLL …
    name            varchar(120) NOT NULL,
    description     text,
    category        varchar(40)  NOT NULL,              -- FOUNDATION, LIFECYCLE, TIME, PAY, TALENT, SERVICES, COMPLIANCE, ANALYTICS
    status          varchar(20)  NOT NULL DEFAULT 'AVAILABLE', -- AVAILABLE, BETA, COMING_SOON, RETIRED
    sort_order      int          NOT NULL DEFAULT 0,
    always_included boolean      NOT NULL DEFAULT false  -- e.g. ORGANIZATION, ACCESS
);

CREATE TABLE module_dependency (
    module_code     varchar(40) NOT NULL REFERENCES module(code),
    depends_on_code varchar(40) NOT NULL REFERENCES module(code),
    PRIMARY KEY (module_code, depends_on_code),
    CHECK (module_code <> depends_on_code)
);

CREATE TABLE feature (
    code        varchar(80)  PRIMARY KEY,               -- ATTENDANCE.GEOFENCING
    module_code varchar(40)  NOT NULL REFERENCES module(code),
    name        varchar(120) NOT NULL,
    description text,
    default_on  boolean      NOT NULL DEFAULT true
);

-- ---------------------------------------------------------------- Plans
CREATE TABLE plan (
    id          uuid PRIMARY KEY,
    code        varchar(40)  NOT NULL,                  -- TRIAL, STARTER, GROWTH, ENTERPRISE
    version     int          NOT NULL,
    name        varchar(120) NOT NULL,
    description text,
    pricing_model  varchar(20) NOT NULL,                -- PER_EMPLOYEE, FLAT
    price_amount   numeric(12,2) NOT NULL,
    currency       char(3)     NOT NULL DEFAULT 'INR',
    billing_period varchar(10) NOT NULL,                -- MONTHLY, ANNUAL
    is_trial    boolean      NOT NULL DEFAULT false,
    trial_days  int,
    max_employees  int,
    max_users      int,
    max_storage_gb int,
    max_api_calls_per_day int,
    status      varchar(20)  NOT NULL DEFAULT 'DRAFT',  -- DRAFT, PUBLISHED, RETIRED
    created_at  timestamptz  NOT NULL DEFAULT now(),
    created_by  uuid         NOT NULL,
    UNIQUE (code, version)
);

CREATE TABLE plan_module (
    plan_id     uuid        NOT NULL REFERENCES plan(id),
    module_code varchar(40) NOT NULL REFERENCES module(code),
    PRIMARY KEY (plan_id, module_code)
);

CREATE TABLE plan_feature (
    plan_id      uuid        NOT NULL REFERENCES plan(id),
    feature_code varchar(80) NOT NULL REFERENCES feature(code),
    enabled      boolean     NOT NULL,
    PRIMARY KEY (plan_id, feature_code)
);

-- ---------------------------------------------------------------- Tenants
CREATE TABLE tenant (
    id            uuid PRIMARY KEY,
    code          varchar(30)  NOT NULL UNIQUE,          -- slug, immutable
    name          varchar(200) NOT NULL,
    legal_name    varchar(200),
    country       char(2)      NOT NULL DEFAULT 'IN',
    region        varchar(20)  NOT NULL DEFAULT 'ap-south-1',
    status        varchar(20)  NOT NULL,                 -- TRIAL, ACTIVE, GRACE, READ_ONLY, SUSPENDED, CLOSED
    primary_admin_email varchar(254) NOT NULL,
    primary_admin_name  varchar(200) NOT NULL,
    company_domain varchar(253),                          -- one trial per domain
    signup_source  varchar(20) NOT NULL DEFAULT 'ADMIN',  -- ADMIN, SELF_SERVICE
    created_at    timestamptz  NOT NULL DEFAULT now(),
    created_by    uuid,
    updated_at    timestamptz  NOT NULL DEFAULT now(),
    updated_by    uuid,
    version       bigint       NOT NULL DEFAULT 0,
    CHECK (code ~ '^[a-z][a-z0-9-]{2,29}$')
);
CREATE UNIQUE INDEX ux_tenant_trial_domain ON tenant (company_domain) WHERE signup_source = 'SELF_SERVICE';

CREATE TABLE tenant_status_history (
    id          uuid PRIMARY KEY,
    tenant_id   uuid        NOT NULL REFERENCES tenant(id),
    from_status varchar(20),
    to_status   varchar(20) NOT NULL,
    reason      text        NOT NULL,
    changed_at  timestamptz NOT NULL DEFAULT now(),
    changed_by  uuid                                     -- null = system job
);
CREATE INDEX ix_tsh_tenant ON tenant_status_history (tenant_id, changed_at DESC);

-- ---------------------------------------------------------------- Subscriptions
CREATE TABLE subscription (
    id            uuid PRIMARY KEY,
    tenant_id     uuid        NOT NULL REFERENCES tenant(id),
    plan_id       uuid        NOT NULL REFERENCES plan(id),
    status        varchar(20) NOT NULL,                  -- TRIALING, ACTIVE, GRACE, EXPIRED, CANCELLED
    period_start  date        NOT NULL,
    period_end    date        NOT NULL,
    seats         int,                                   -- billed employees
    price_amount  numeric(12,2) NOT NULL,                -- snapshot at purchase
    currency      char(3)     NOT NULL,
    auto_renew    boolean     NOT NULL DEFAULT false,
    created_at    timestamptz NOT NULL DEFAULT now(),
    created_by    uuid,
    version       bigint      NOT NULL DEFAULT 0,
    CHECK (period_end > period_start)
);
-- BR-1: one current subscription per tenant
CREATE UNIQUE INDEX ux_subscription_current ON subscription (tenant_id)
    WHERE status IN ('TRIALING', 'ACTIVE', 'GRACE');

-- Per-tenant overrides on top of the plan (add-ons, extra limits, temporary grants)
CREATE TABLE entitlement_override (
    id            uuid PRIMARY KEY,
    tenant_id     uuid        NOT NULL REFERENCES tenant(id),
    kind          varchar(20) NOT NULL,                  -- MODULE, FEATURE, LIMIT
    ref_code      varchar(80) NOT NULL,                  -- module/feature code or limit name
    enabled       boolean,                               -- MODULE/FEATURE
    limit_value   bigint,                                -- LIMIT
    valid_from    date        NOT NULL DEFAULT current_date,
    valid_to      date        NOT NULL DEFAULT 'infinity',
    reason        text        NOT NULL,
    created_at    timestamptz NOT NULL DEFAULT now(),
    created_by    uuid        NOT NULL,
    EXCLUDE USING gist (tenant_id WITH =, kind WITH =, ref_code WITH =, daterange(valid_from, valid_to) WITH &&)
);

-- ---------------------------------------------------------------- Billing (manual in S15)
CREATE TABLE invoice (
    id             uuid PRIMARY KEY,
    number         varchar(30)   NOT NULL UNIQUE,        -- INV-2027-000123
    tenant_id      uuid          NOT NULL REFERENCES tenant(id),
    subscription_id uuid         NOT NULL REFERENCES subscription(id),
    period_start   date          NOT NULL,
    period_end     date          NOT NULL,
    subtotal       numeric(14,2) NOT NULL,
    tax_amount     numeric(14,2) NOT NULL,
    total          numeric(14,2) NOT NULL,
    currency       char(3)       NOT NULL,
    status         varchar(20)   NOT NULL,               -- DRAFT, ISSUED, PAID, PARTIALLY_PAID, VOID
    issued_at      timestamptz,
    due_date       date,
    pdf_object_key varchar(500),
    created_at     timestamptz   NOT NULL DEFAULT now()
);

CREATE TABLE invoice_line (
    id          uuid PRIMARY KEY,
    invoice_id  uuid          NOT NULL REFERENCES invoice(id),
    description varchar(300)  NOT NULL,
    quantity    numeric(12,2) NOT NULL,
    unit_price  numeric(12,2) NOT NULL,
    amount      numeric(14,2) NOT NULL
);

CREATE TABLE payment (
    id          uuid PRIMARY KEY,
    invoice_id  uuid          NOT NULL REFERENCES invoice(id),
    amount      numeric(14,2) NOT NULL CHECK (amount > 0),
    paid_on     date          NOT NULL,
    method      varchar(20)   NOT NULL,                  -- BANK_TRANSFER, UPI, CHEQUE, CARD, GATEWAY
    reference   varchar(100),
    recorded_by uuid          NOT NULL,
    recorded_at timestamptz   NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------- Usage
CREATE TABLE usage_snapshot (
    tenant_id        uuid   NOT NULL REFERENCES tenant(id),
    snapshot_date    date   NOT NULL,
    active_employees int    NOT NULL,
    active_users     int    NOT NULL,
    storage_bytes    bigint NOT NULL,
    api_calls        bigint NOT NULL,
    PRIMARY KEY (tenant_id, snapshot_date)
);

-- ---------------------------------------------------------------- Operations
CREATE TABLE announcement (
    id          uuid PRIMARY KEY,
    title       varchar(200) NOT NULL,
    body        text         NOT NULL,
    severity    varchar(20)  NOT NULL,                   -- INFO, MAINTENANCE, CRITICAL
    audience    varchar(20)  NOT NULL,                   -- ALL, TENANTS, PLAN
    audience_refs uuid[],                                -- tenant ids or plan ids
    starts_at   timestamptz  NOT NULL,
    ends_at     timestamptz,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    created_by  uuid         NOT NULL
);

CREATE TABLE support_access (
    id            uuid PRIMARY KEY,
    tenant_id     uuid        NOT NULL REFERENCES tenant(id),
    requested_by  uuid        NOT NULL,                  -- platform support user
    reason        text        NOT NULL,
    scope         varchar(20) NOT NULL,                  -- READ_ONLY, READ_WRITE
    duration_hours int        NOT NULL CHECK (duration_hours BETWEEN 1 AND 72),
    status        varchar(20) NOT NULL,                  -- REQUESTED, APPROVED, REJECTED, ACTIVE, EXPIRED, REVOKED
    decided_by    uuid,                                  -- tenant admin
    decided_at    timestamptz,
    starts_at     timestamptz,
    expires_at    timestamptz,
    created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_support_access_active ON support_access (tenant_id) WHERE status = 'ACTIVE';

CREATE TABLE support_ticket (
    id          uuid PRIMARY KEY,
    number      varchar(20)  NOT NULL UNIQUE,            -- SUP-000123
    tenant_id   uuid         NOT NULL REFERENCES tenant(id),
    raised_by   uuid         NOT NULL,
    category    varchar(40)  NOT NULL,
    priority    varchar(10)  NOT NULL,                   -- LOW, MEDIUM, HIGH, URGENT
    subject     varchar(200) NOT NULL,
    description text         NOT NULL,
    status      varchar(30)  NOT NULL,                   -- OPEN, IN_PROGRESS, WAITING_ON_CUSTOMER, RESOLVED, CLOSED
    assigned_to uuid,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE platform_setting (
    key        varchar(100) PRIMARY KEY,                 -- trial.default_days, grace.days, readonly.days
    value      jsonb        NOT NULL,
    updated_at timestamptz  NOT NULL DEFAULT now(),
    updated_by uuid
);

-- Transactional outbox (ADR 0003); shared shape across all services
CREATE TABLE outbox (
    id           uuid PRIMARY KEY,
    aggregate_type varchar(60)  NOT NULL,
    aggregate_id   uuid         NOT NULL,
    event_type     varchar(120) NOT NULL,
    tenant_id      uuid,
    payload        jsonb        NOT NULL,
    created_at     timestamptz  NOT NULL DEFAULT now(),
    published_at   timestamptz
);
CREATE INDEX ix_outbox_unpublished ON outbox (created_at) WHERE published_at IS NULL;
