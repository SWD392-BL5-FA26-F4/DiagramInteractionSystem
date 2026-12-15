package com.dics.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "diagrams")
public class Diagram {

    @Id
    private String id = UUID.randomUUID().toString();

    private String ownerId;

    private String name;

    private String description;

    private String diagramType;

    @Lob
    private String content;

    private String currentVersionId;

    @Column(unique = true)
    private String shareToken;

    @Enumerated(EnumType.STRING)
    private AccessPermission sharePermission;

    private Instant shareExpiresAt;

    private boolean allowEditorSnapshot = true;

    private boolean allowEditorRestore = false;

    private Instant createdAt = Instant.now();

    private Instant updatedAt = Instant.now();

    public Diagram() {
    }

    public Diagram(String ownerId, String name, String description, String diagramType, String content) {
        this.ownerId = ownerId;
        this.name = name;
        this.description = description;
        this.diagramType = diagramType;
        this.content = content;
    }

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }

    public void touch() {
        this.updatedAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getDiagramType() {
        return diagramType;
    }

    public void setDiagramType(String diagramType) {
        this.diagramType = diagramType;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getCurrentVersionId() {
        return currentVersionId;
    }

    public void setCurrentVersionId(String currentVersionId) {
        this.currentVersionId = currentVersionId;
    }

    public String getShareToken() {
        return shareToken;
    }

    public void setShareToken(String shareToken) {
        this.shareToken = shareToken;
    }

    public AccessPermission getSharePermission() {
        return sharePermission;
    }

    public void setSharePermission(AccessPermission sharePermission) {
        this.sharePermission = sharePermission;
    }

    public Instant getShareExpiresAt() {
        return shareExpiresAt;
    }

    public void setShareExpiresAt(Instant shareExpiresAt) {
        this.shareExpiresAt = shareExpiresAt;
    }

    public boolean isAllowEditorSnapshot() {
        return allowEditorSnapshot;
    }

    public void setAllowEditorSnapshot(boolean allowEditorSnapshot) {
        this.allowEditorSnapshot = allowEditorSnapshot;
    }

    public boolean isAllowEditorRestore() {
        return allowEditorRestore;
    }

    public void setAllowEditorRestore(boolean allowEditorRestore) {
        this.allowEditorRestore = allowEditorRestore;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
