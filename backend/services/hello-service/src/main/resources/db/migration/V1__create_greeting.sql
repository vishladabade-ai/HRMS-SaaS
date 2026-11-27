CREATE TABLE greeting (
    id         BINARY(16)   NOT NULL,
    message    VARCHAR(200) NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO greeting (id, message, created_at)
VALUES (UUID_TO_BIN(UUID()), 'Hello from hrms_hello (MySQL, Flyway V1)', UTC_TIMESTAMP(6));
