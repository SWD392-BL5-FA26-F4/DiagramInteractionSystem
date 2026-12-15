package com.dics.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "diagram_sessions")
public class DiagramSession {

    @Id
    private String id = UUID.randomUUID().toString();

    private String diagramId;

    @Enumerated(EnumType.STRING)
    private SessionStatus status;

    private Instant startedAt = Instant.now();

    private Instant endedAt;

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
        if (startedAt == null) {
            startedAt = Instant.now();
        }
        if (status == null) {
            status = SessionStatus.CREATED;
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
}
