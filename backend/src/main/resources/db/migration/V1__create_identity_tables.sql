CREATE TABLE app_user (
    id                uuid        PRIMARY KEY,
    email             text        NOT NULL,
    email_normalized  text        NOT NULL,
    email_verified    boolean     NOT NULL DEFAULT false,
    email_verified_at timestamptz NULL,
    display_name      text        NULL,
    created_at        timestamptz NOT NULL,
    updated_at        timestamptz NOT NULL,
    deleted_at        timestamptz NULL,
    CONSTRAINT uq_app_user_email_normalized UNIQUE (email_normalized)
);

CREATE INDEX idx_app_user_deleted_at ON app_user (deleted_at) WHERE deleted_at IS NULL;

CREATE TABLE user_credential (
    id               uuid        PRIMARY KEY,
    user_id          uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    provider         text        NOT NULL,
    provider_subject text        NULL,
    password_hash    text        NULL,
    created_at       timestamptz NOT NULL,
    updated_at       timestamptz NOT NULL,
    CONSTRAINT chk_user_credential_provider CHECK (provider IN ('PASSWORD', 'GOOGLE')),
    CONSTRAINT chk_user_credential_payload CHECK (
        (provider = 'PASSWORD' AND password_hash IS NOT NULL AND provider_subject IS NULL)
        OR (provider = 'GOOGLE' AND provider_subject IS NOT NULL)
    )
);

CREATE UNIQUE INDEX uq_user_credential_user_provider
    ON user_credential (user_id, provider);

CREATE UNIQUE INDEX uq_user_credential_provider_subject
    ON user_credential (provider, provider_subject)
    WHERE provider_subject IS NOT NULL;

CREATE TABLE refresh_token (
    id             uuid        PRIMARY KEY,
    user_id        uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    family_id      uuid        NOT NULL,
    token_hash     text        NOT NULL,
    device_label   text        NULL,
    issued_at      timestamptz NOT NULL,
    expires_at     timestamptz NOT NULL,
    revoked_at     timestamptz NULL,
    replaced_by_id uuid        NULL REFERENCES refresh_token (id) ON DELETE SET NULL,
    CONSTRAINT uq_refresh_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_refresh_token_user_id ON refresh_token (user_id);
CREATE INDEX idx_refresh_token_family_id ON refresh_token (family_id);
CREATE INDEX idx_refresh_token_expires_at ON refresh_token (expires_at);

CREATE TABLE email_verification_token (
    id         uuid        PRIMARY KEY,
    user_id    uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    token_hash text        NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT uq_email_verification_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_email_verification_token_user_id ON email_verification_token (user_id);

CREATE TABLE password_reset_token (
    id         uuid        PRIMARY KEY,
    user_id    uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    token_hash text        NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT uq_password_reset_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_password_reset_token_user_id ON password_reset_token (user_id);
