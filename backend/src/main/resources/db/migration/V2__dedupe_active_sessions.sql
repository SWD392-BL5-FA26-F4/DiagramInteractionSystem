-- Before UNIQUE(active_diagram_id): collapse duplicate ACTIVE sessions per diagram.
-- Keep the most recently started ACTIVE session; end the rest (mirrors the grace-final state).
UPDATE diagram_sessions s
JOIN (
    SELECT diagram_id, MAX(started_at) AS keep_started
    FROM diagram_sessions
    WHERE status = 'ACTIVE'
    GROUP BY diagram_id
) k ON s.diagram_id = k.diagram_id
SET s.status = 'ENDED', s.ended_at = COALESCE(s.ended_at, NOW())
WHERE s.status = 'ACTIVE' AND s.started_at < k.keep_started;
