-- Master v1.2 schema: seq/flush markers, temp snapshot, version provenance, indexes.
-- MySQL 8 syntax. On H2 (tests) Flyway is disabled and Hibernate create-drop builds the same columns.

ALTER TABLE diagrams
    ADD COLUMN server_seq BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN last_flushed_seq BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN flushed_at TIMESTAMP NULL,
    ADD COLUMN object_version BIGINT NULL,
    ADD INDEX idx_diagrams_owner_updated (owner_id, updated_at);

ALTER TABLE diagram_sessions
    ADD COLUMN last_active_at TIMESTAMP NULL,
    ADD COLUMN temp_snapshot LONGTEXT NULL,
    ADD COLUMN last_snapshot_at TIMESTAMP NULL,
    ADD COLUMN last_snapshot_seq BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN flushed_seq BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN flushed_at TIMESTAMP NULL,
    ADD INDEX idx_sessions_diagram_status (diagram_id, status),
    ADD INDEX idx_sessions_status_last_active (status, last_active_at);

ALTER TABLE diagram_versions
    ADD COLUMN session_id VARCHAR(255) NULL,
    ADD COLUMN server_seq BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN source VARCHAR(32) NULL;

ALTER TABLE session_participants
    ADD INDEX idx_participants_session_user (session_id, user_id),
    ADD INDEX idx_participants_session_left (session_id, left_at),
    ADD INDEX idx_participants_user_joined (user_id, joined_at);

ALTER TABLE diagram_accesses
    ADD INDEX idx_accesses_user_diagram (user_id, diagram_id);

-- Backfill grace heartbeat for historical ACTIVE sessions.
UPDATE diagram_sessions SET last_active_at = started_at WHERE last_active_at IS NULL;
UPDATE diagram_versions SET source = 'MANUAL' WHERE source IS NULL;
