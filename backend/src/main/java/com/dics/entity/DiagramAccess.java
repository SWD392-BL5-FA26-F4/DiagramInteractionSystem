package com.dics.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "diagram_accesses",
        uniqueConstraints = @UniqueConstraint(name = "uk_diagram_accesses_diagram_user",
                columnNames = {"diagramId", "userId"}),
        indexes = @Index(name = "idx_accesses_user_diagram", columnList = "userId,diagramId"))
public class DiagramAccess {

    @Id
    private String id = UUID.randomUUID().toString();

    private String diagramId;

    private String userId;

    @Enumerated(EnumType.STRING)
    private AccessPermission permission;

    private Instant grantedAt = Instant.now();

    public DiagramAccess() {
    }

    public DiagramAccess(String diagramId, String userId, AccessPermission permission) {
        this.diagramId = diagramId;
        this.userId = userId;
        this.permission = permission;
    }

    @PrePersist
    public void prePersist() {
        if (grantedAt == null) {
            grantedAt = Instant.now();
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

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public AccessPermission getPermission() {
        return permission;
    }

    public void setPermission(AccessPermission permission) {
        this.permission = permission;
    }

    public Instant getGrantedAt() {
        return grantedAt;
    }

    public void setGrantedAt(Instant grantedAt) {
        this.grantedAt = grantedAt;
    }
}
