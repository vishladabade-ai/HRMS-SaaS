-- Module 01 Platform: product catalog (reference data, not tenant-scoped).
-- Tenant, plan, subscription, invoice … tables follow in Sprint 3 (V3+), see docs/design/platform-db.sql.

CREATE TABLE module (
    code            VARCHAR(40)  NOT NULL,                 -- CORE_HR, PAYROLL, …
    number          INT          NOT NULL,                 -- 1..40, as in the product blueprint
    name            VARCHAR(120) NOT NULL,
    description     VARCHAR(500) NOT NULL,
    category        VARCHAR(20)  NOT NULL,                 -- FOUNDATION, LIFECYCLE, TIME, PAY, TALENT, SERVICES, COMPLIANCE, ANALYTICS
    status          VARCHAR(20)  NOT NULL DEFAULT 'COMING_SOON', -- AVAILABLE, BETA, COMING_SOON, RETIRED
    planned_release VARCHAR(5)   NOT NULL,                 -- R1 (MVP) … R7, from docs/sprint-plan.md
    always_included BOOLEAN      NOT NULL DEFAULT FALSE,   -- part of every plan (e.g. ORGANIZATION)
    assignable      BOOLEAN      NOT NULL DEFAULT TRUE,    -- can be put in a plan (PLATFORM cannot)
    sort_order      INT          NOT NULL,
    PRIMARY KEY (code),
    UNIQUE KEY ux_module_number (number),
    CONSTRAINT ck_module_code CHECK (REGEXP_LIKE(code, '^[A-Z][A-Z0-9_]{1,39}$', 'c')),
    CONSTRAINT ck_module_number CHECK (number BETWEEN 1 AND 99),
    CONSTRAINT ck_module_category CHECK (category IN
        ('FOUNDATION', 'LIFECYCLE', 'TIME', 'PAY', 'TALENT', 'SERVICES', 'COMPLIANCE', 'ANALYTICS')),
    CONSTRAINT ck_module_status CHECK (status IN ('AVAILABLE', 'BETA', 'COMING_SOON', 'RETIRED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE module_dependency (
    module_code     VARCHAR(40) NOT NULL,
    depends_on_code VARCHAR(40) NOT NULL,
    PRIMARY KEY (module_code, depends_on_code),
    CONSTRAINT fk_moddep_module  FOREIGN KEY (module_code)     REFERENCES module (code),
    CONSTRAINT fk_moddep_depends FOREIGN KEY (depends_on_code) REFERENCES module (code),
    CONSTRAINT ck_moddep_self CHECK (module_code <> depends_on_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE feature (
    code        VARCHAR(80)  NOT NULL,                     -- ATTENDANCE.GEOFENCING
    module_code VARCHAR(40)  NOT NULL,
    name        VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    default_on  BOOLEAN      NOT NULL DEFAULT TRUE,
    PRIMARY KEY (code),
    CONSTRAINT fk_feature_module FOREIGN KEY (module_code) REFERENCES module (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
