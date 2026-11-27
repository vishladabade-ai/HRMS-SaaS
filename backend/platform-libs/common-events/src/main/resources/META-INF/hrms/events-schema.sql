-- common-events tables (MySQL 8.4). Every service that publishes events copies this into its own
-- Flyway migration (e.g. V3__outbox.sql). The service refuses to start if the tables are missing.
-- Not tenant-scoped on purpose: the dispatcher works across tenants; tenant_id is carried per event.

CREATE TABLE IF NOT EXISTS outbox_event (
    id              BINARY(16)    NOT NULL,             -- event id, UUIDv7
    event_type      VARCHAR(150)  NOT NULL,             -- corehr.employee.created.v1
    source          VARCHAR(60)   NOT NULL,             -- publishing service
    tenant_id       BINARY(16)    NULL,                 -- NULL for platform-level events
    subject         VARCHAR(200)  NOT NULL,             -- aggregate, e.g. employee/0193…
    occurred_at     DATETIME(6)   NOT NULL,             -- UTC
    correlation_id  VARCHAR(64)   NULL,
    actor_id        BINARY(16)    NULL,
    payload         JSON          NOT NULL,
    status          VARCHAR(12)   NOT NULL,             -- PENDING, PROCESSING, DELIVERED, DEAD
    attempts        INT           NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6)   NOT NULL,
    locked_until    DATETIME(6)   NULL,                 -- PROCESSING lease; expired lease = crashed worker
    last_error      VARCHAR(1000) NULL,
    delivered_at    DATETIME(6)   NULL,
    PRIMARY KEY (id),
    KEY ix_outbox_due (status, next_attempt_at),
    KEY ix_outbox_tenant (tenant_id, occurred_at),
    KEY ix_outbox_type (event_type, occurred_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- One row per (handler, event) that completed: makes every handler idempotent.
CREATE TABLE IF NOT EXISTS processed_event (
    handler      VARCHAR(100) NOT NULL,
    event_id     BINARY(16)   NOT NULL,
    processed_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (handler, event_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
