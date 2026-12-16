-- Idempotent final flush (master §7.8/§12.4): at most one FINAL_FLUSH version per session.
ALTER TABLE diagram_versions
    ADD COLUMN final_flush_session_id VARCHAR(255)
        GENERATED ALWAYS AS (CASE WHEN source = 'FINAL_FLUSH' THEN session_id ELSE NULL END) STORED,
    ADD UNIQUE INDEX uk_versions_one_final_flush (final_flush_session_id),
    ADD INDEX idx_versions_session_source (session_id, source);
