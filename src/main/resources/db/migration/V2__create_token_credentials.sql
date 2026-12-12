CREATE TABLE token_credential (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id INT NOT NULL REFERENCES usuario (id_usuario),
    token_hash VARCHAR(64) COLLATE "C" NOT NULL UNIQUE
        CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    issued_at TIMESTAMPTZ NOT NULL,
    last_activity_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    CHECK (last_activity_at >= issued_at),
    CHECK (expires_at > last_activity_at),
    CHECK (revoked_at IS NULL OR revoked_at >= issued_at)
);

CREATE INDEX idx_token_credential_user ON token_credential (user_id);
