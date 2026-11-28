-- Local copy of each tenant's lifecycle status, kept in sync from platform-service events
-- (platform.tenant.created.v1 / status-changed.v1). Login refuses users of SUSPENDED/CLOSED tenants
-- (FRD 01 PLT-005) without calling platform-service on every login.
CREATE TABLE tenant_state (
    tenant_id  BINARY(16)  NOT NULL,
    code       VARCHAR(30) NOT NULL,
    status     VARCHAR(12) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (tenant_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
