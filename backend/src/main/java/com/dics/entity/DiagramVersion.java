package com.dics.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable version snapshot (master v1.2 §5.4).
 * UNIQUE(diagramId, versionNumber) is kept. FINAL_FLUSH rows carry sessionId +
 * serverSeq; the generated column {@code finalFlushSessionId} (= sessionId only
 * for FINAL_FLUSH, else NULL) + UNIQUE guarantees at most one FINAL_FLUSH per
 * session (idempotent grace sweeper, Flyway V4).
 */
@Entity
@Table(name = "diagram_versions",
        uniqueConstraints = @UniqueConstraint(name = "uk_diagram_versions_diagram_number",
                columnNames = {"diagramId", "versionNumber"}))
public class DiagramVersion {

    @Id
    private String id = UUID.randomUUID().toString();

    private String diagramId;

    private int versionNumber;

    @Lob
    private String snapshot;

    private String createdBy;

    private String description;

    private Instant createdAt = Instant.now();

    // ---- v1.2 provenance (§5.4) ----

    /** Owning session for FINAL_FLUSH rows; null for MANUAL/RESTORE. */
    private String sessionId;

    /** serverSeq at the moment this version was sealed. */
    private long serverSeq = 0L;

    @Enumerated(EnumType.STRING)
    private VersionSource source;

    /** DB-generated STORED column (= sessionId when source='FINAL_FLUSH'); read-only in JPA. */
    @Column(name = "final_flush_session_id", insertable = false, updatable = false)
    private String finalFlushSessionId;

    public DiagramVersion() {
    }

    public DiagramVersion(String diagramId, int versionNumber, String snapshot, String createdBy, String description) {
        this.diagramId = diagramId;
        this.versionNumber = versionNumber;
        this.snapshot = snapshot;
        this.createdBy = createdBy;
        this.description = description;
    }

    public DiagramVersion(String diagramId, int versionNumber, String snapshot, String createdBy) {
        this(diagramId, versionNumber, snapshot, createdBy, null);
    }

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (source == null) {
            source = VersionSource.MANUAL;
        }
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

    public int getVersionNumber() {
        return versionNumber;
    }

    public void setVersionNumber(int versionNumber) {
        this.versionNumber = versionNumber;
    }

    public String getSnapshot() {
        return snapshot;
    }

    public void setSnapshot(String snapshot) {
        this.snapshot = snapshot;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public long getServerSeq() {
        return serverSeq;
    }

    public void setServerSeq(long serverSeq) {
        this.serverSeq = serverSeq;
    }

    public VersionSource getSource() {
        return source;
    }

    public void setSource(VersionSource source) {
        this.source = source;
    }

    public String getFinalFlushSessionId() {
        return finalFlushSessionId;
    }

    public void setFinalFlushSessionId(String finalFlushSessionId) {
        this.finalFlushSessionId = finalFlushSessionId;
    }
}
