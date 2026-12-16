package com.dics.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Collaboration session (master v1.2 §5.3/§7.6-7.9).
 * Exactly one ACTIVE session per diagram is enforced by the generated column
 * {@code activeDiagramId} (= diagramId while ACTIVE, else NULL) + UNIQUE index
 * created by Flyway (see V3 migration). Status ACTIVE includes the 2-minute
 * grace window with zero participants; only the grace sweeper ends it.
 */
@Entity
@Table(name = "diagram_sessions", indexes = {
        @Index(name = "idx_sessions_diagram_status", columnList = "diagramId,status"),
        @Index(name = "idx_sessions_status_last_active", columnList = "status,lastActiveAt")
})
public class DiagramSession {

    @Id
    private String id = UUID.randomUUID().toString();

    private String diagramId;

    @Enumerated(EnumType.STRING)
    private SessionStatus status;

    private Instant startedAt = Instant.now();

    private Instant endedAt;

    // ---- v1.2 grace / temp-snapshot markers (§5.3) ----

    /** Last join/activity/leave heartbeat; grace expiry is measured from here. */
    private Instant lastActiveAt;

    /** DB-persisted temporary snapshot (NOT a DiagramVersion). RAM-only temp snapshots are forbidden. */
    @Lob
    private String tempSnapshot;

    private Instant lastSnapshotAt;

    private long lastSnapshotSeq = 0L;

    private long flushedSeq = 0L;

    private Instant flushedAt;

    /** DB-generated STORED column; read-only in JPA. UNIQUE(active_diagram_id) guarantees one ACTIVE. */
    @Column(name = "active_diagram_id", insertable = false, updatable = false)
    private String activeDiagramId;

    public DiagramSession() {
    }

    public DiagramSession(String diagramId, SessionStatus status) {
        this.diagramId = diagramId;
        this.status = status;
    }

    public DiagramSession(String diagramId, SessionStatus status, Instant startedAt) {
        this.diagramId = diagramId;
        this.status = status;
        this.startedAt = startedAt;
    }

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (startedAt == null) {
            startedAt = now;
        }
        if (status == null) {
            status = SessionStatus.CREATED;
        }
        if (lastActiveAt == null) {
            lastActiveAt = now;
        }
    }

    /** Record activity (join/leave/ops) so the grace timer resets. */
    public void touchActivity() {
        this.lastActiveAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getDiagramId() {
        return diagramId;
    }

    public void setDiagramId(String diagramId) {
        this.diagramId = diagramId;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public void setStatus(SessionStatus status) {
        this.status = status;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(Instant endedAt) {
        this.endedAt = endedAt;
    }

    public Instant getLastActiveAt() {
        return lastActiveAt;
    }

    public void setLastActiveAt(Instant lastActiveAt) {
        this.lastActiveAt = lastActiveAt;
    }

    public String getTempSnapshot() {
        return tempSnapshot;
    }

    public void setTempSnapshot(String tempSnapshot) {
        this.tempSnapshot = tempSnapshot;
    }

    public Instant getLastSnapshotAt() {
        return lastSnapshotAt;
    }

    public void setLastSnapshotAt(Instant lastSnapshotAt) {
        this.lastSnapshotAt = lastSnapshotAt;
    }

    public long getLastSnapshotSeq() {
        return lastSnapshotSeq;
    }

    public void setLastSnapshotSeq(long lastSnapshotSeq) {
        this.lastSnapshotSeq = lastSnapshotSeq;
    }

    public long getFlushedSeq() {
        return flushedSeq;
    }

    public void setFlushedSeq(long flushedSeq) {
        this.flushedSeq = flushedSeq;
    }

    public Instant getFlushedAt() {
        return flushedAt;
    }

    public void setFlushedAt(Instant flushedAt) {
        this.flushedAt = flushedAt;
    }

    public String getActiveDiagramId() {
        return activeDiagramId;
    }

    public void setActiveDiagramId(String activeDiagramId) {
        this.activeDiagramId = activeDiagramId;
    }
}
