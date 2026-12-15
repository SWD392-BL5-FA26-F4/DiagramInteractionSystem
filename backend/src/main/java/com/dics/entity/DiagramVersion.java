package com.dics.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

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
}
