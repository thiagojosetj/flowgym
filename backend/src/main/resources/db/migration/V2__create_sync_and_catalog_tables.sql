CREATE TABLE catalog_release (
    version      integer     PRIMARY KEY CHECK (version >= 1),
    checksum     text        NOT NULL,
    payload      jsonb       NOT NULL,
    published_at timestamptz NOT NULL
);

CREATE TABLE sync_aggregate (
    owner_user_id     uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    entity_type       text        NOT NULL,
    entity_id         text        NOT NULL,
    server_version    bigint      NOT NULL CHECK (server_version >= 1),
    payload           jsonb       NOT NULL,
    client_updated_at timestamptz NOT NULL,
    updated_at        timestamptz NOT NULL,
    deleted_at        timestamptz NULL,
    PRIMARY KEY (owner_user_id, entity_type, entity_id),
    CONSTRAINT chk_sync_aggregate_entity_type CHECK (
        entity_type IN (
            'workout_template',
            'workout_session',
            'custom_exercise',
            'routine',
            'body_measurement',
            'goal',
            'user_setting'
        )
    )
);

CREATE INDEX idx_sync_aggregate_deleted_at
    ON sync_aggregate (deleted_at)
    WHERE deleted_at IS NOT NULL;

CREATE TABLE sync_event (
    owner_user_id     uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    entity_type       text        NOT NULL,
    entity_id         text        NOT NULL,
    payload           jsonb       NOT NULL,
    client_created_at timestamptz NOT NULL,
    created_at        timestamptz NOT NULL,
    PRIMARY KEY (owner_user_id, entity_type, entity_id),
    CONSTRAINT chk_sync_event_entity_type CHECK (
        entity_type IN (
            'routine_adjustment',
            'personal_record',
            'user_achievement'
        )
    )
);

CREATE TABLE change_log (
    seq            bigserial   PRIMARY KEY,
    owner_user_id  uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    entity_type    text        NOT NULL,
    entity_id      text        NOT NULL,
    server_version bigint      NOT NULL CHECK (server_version >= 1),
    deleted        boolean     NOT NULL DEFAULT false,
    created_at     timestamptz NOT NULL,
    CONSTRAINT chk_change_log_entity_type CHECK (
        entity_type IN (
            'workout_template',
            'workout_session',
            'custom_exercise',
            'routine',
            'body_measurement',
            'goal',
            'user_setting',
            'routine_adjustment',
            'personal_record',
            'user_achievement'
        )
    )
);

CREATE INDEX idx_change_log_owner_seq ON change_log (owner_user_id, seq);

CREATE TABLE sync_user_retention (
    owner_user_id    uuid        PRIMARY KEY REFERENCES app_user (id) ON DELETE CASCADE,
    min_valid_cursor bigint      NOT NULL DEFAULT 0 CHECK (min_valid_cursor >= 0),
    last_purged_at   timestamptz NOT NULL
);
