-- Exactly one ACTIVE session per diagram (master §12.5): generated column + UNIQUE.
ALTER TABLE diagram_sessions
    ADD COLUMN active_diagram_id VARCHAR(255)
        GENERATED ALWAYS AS (CASE WHEN status = 'ACTIVE' THEN diagram_id ELSE NULL END) STORED,
    ADD UNIQUE INDEX uk_sessions_one_active (active_diagram_id);
