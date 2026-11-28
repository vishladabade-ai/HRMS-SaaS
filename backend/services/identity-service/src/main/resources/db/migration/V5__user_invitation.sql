-- identity-service: one-time invitation links that let an INVITED user set a first password (FRD 03).
-- Only a SHA-256 hash of the token is stored: a database leak cannot be turned into working links.
-- Not tenant-scoped (like user_account): the invite page is opened before anyone is signed in.

CREATE TABLE user_invitation (
    id          BINARY(16)  NOT NULL,
    user_id     BINARY(16)  NOT NULL,
    token_hash  CHAR(64)    NOT NULL,                  -- hex SHA-256 of the token in the link
    expires_at  DATETIME(6) NOT NULL,
    accepted_at DATETIME(6) NULL,
    revoked_at  DATETIME(6) NULL,                      -- replaced by a newer invitation
    created_at  DATETIME(6) NOT NULL,
    created_by  BINARY(16)  NOT NULL,
    updated_at  DATETIME(6) NOT NULL,
    updated_by  BINARY(16)  NOT NULL,
    version     BIGINT      NOT NULL,
    deleted_at  DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY ux_invitation_token (token_hash),
    KEY ix_invitation_user (user_id, accepted_at, revoked_at),
    CONSTRAINT fk_invitation_user FOREIGN KEY (user_id) REFERENCES user_account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
