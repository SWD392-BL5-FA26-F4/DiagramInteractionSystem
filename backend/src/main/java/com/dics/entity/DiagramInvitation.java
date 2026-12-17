package com.dics.entity;

import jakarta.persistence.Column;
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
@Table(name = "diagram_invitations",
        uniqueConstraints = @UniqueConstraint(name = "uk_invitations_diagram_email",
                columnNames = {"diagramId", "email"}),
        indexes = {
                @Index(name = "idx_invitations_token", columnList = "token"),
                @Index(name = "idx_invitations_email_status", columnList = "email,status")
        })
public class DiagramInvitation {

    @Id
    private String id = UUID.randomUUID().toString();

    @Column(nullable = false)
    private String diagramId;

    @Column(nullable = false)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccessPermission permission;

    @Column(nullable = false, unique = true)
    private String token = UUID.randomUUID().toString();

    @Column(nullable = false)
    private String invitedByUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvitationStatus status = InvitationStatus.PENDING;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant acceptedAt;

    public DiagramInvitation() {
    }

    public DiagramInvitation(String diagramId, String email, AccessPermission permission,
                             String invitedByUserId, Instant expiresAt) {
        this.diagramId = diagramId;
        this.email = email;
        this.permission = permission;
        this.invitedByUserId = invitedByUserId;
        this.expiresAt = expiresAt;
    }

    @PrePersist
    public void prePersist() {
        if (createdAt == null) createdAt = Instant.now();
        if (token == null) token = UUID.randomUUID().toString();
    }

    public String getId() {
        return id;
    }

    public String getDiagramId() {
        return diagramId;
    }

    public String getEmail() {
        return email;
    }

    public AccessPermission getPermission() {
        return permission;
    }

    public void setPermission(AccessPermission permission) {
        this.permission = permission;
    }

    public String getToken() {
        return token;
    }

    public String getInvitedByUserId() {
        return invitedByUserId;
    }

    public InvitationStatus getStatus() {
        return status;
    }

    public void setStatus(InvitationStatus status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }

    public void setAcceptedAt(Instant acceptedAt) {
        this.acceptedAt = acceptedAt;
    }

    public void prepareInvite(AccessPermission permission, String invitedByUserId, Instant expiresAt) {
        if (status != InvitationStatus.PENDING || this.expiresAt.isBefore(Instant.now())) {
            token = UUID.randomUUID().toString();
        }
        this.permission = permission;
        this.invitedByUserId = invitedByUserId;
        this.status = InvitationStatus.PENDING;
        this.acceptedAt = null;
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;
    }
}
