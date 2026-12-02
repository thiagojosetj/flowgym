CREATE TABLE share_link (
    id                      uuid        PRIMARY KEY,
    owner_user_id           uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    kind                    text        NOT NULL CHECK (kind IN ('WORKOUT_TEMPLATE', 'ROUTINE')),
    source_id               text        NOT NULL,
    title                   text        NOT NULL,
    share_code              text        NOT NULL UNIQUE,
    share_token             text        NOT NULL UNIQUE,
    include_planned_weights boolean     NOT NULL DEFAULT false,
    include_notes           boolean     NOT NULL DEFAULT false,
    snapshot                jsonb       NOT NULL,
    created_at              timestamptz NOT NULL,
    expires_at              timestamptz NULL,
    revoked_at              timestamptz NULL,
    CONSTRAINT chk_share_link_expiration CHECK (expires_at IS NULL OR expires_at > created_at)
);

CREATE INDEX idx_share_link_owner_created
    ON share_link (owner_user_id, created_at DESC);

CREATE INDEX idx_share_link_owner_source
    ON share_link (owner_user_id, kind, source_id);
