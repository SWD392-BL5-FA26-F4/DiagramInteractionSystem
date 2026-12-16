package com.dics.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "session_participants", indexes = {
        @Index(name = "idx_participants_session_user", columnList = "sessionId,userId"),
        @Index(name = "idx_participants_session_left", columnList = "sessionId,leftAt"),
        @Index(name = "idx_participants_user_joined", columnList = "userId,joinedAt")
})
public class SessionParticipant {

    @Id
    private String id = UUID.randomUUID().toString();

    private String sessionId;

    private String userId;

    private String role;

    private Instant joinedAt = Instant.now();

    private Instant leftAt;

    @Enumerated(EnumType.STRING)
    private ConnectionStatus connectionStatus;

    public SessionParticipant() {
    }

    public SessionParticipant(String sessionId, String userId, String role) {
        this.sessionId = sessionId;
        this.userId = userId;
        this.role = role;
    }

    public SessionParticipant(String sessionId, String userId, String role,
                              ConnectionStatus connectionStatus) {
        this.sessionId = sessionId;
        this.userId = userId;
        this.role = role;
        this.connectionStatus = connectionStatus;
    }

    @PrePersist
    public void prePersist() {
        if (joinedAt == null) {
            joinedAt = Instant.now();
        }
        if (connectionStatus == null) {
            connectionStatus = ConnectionStatus.JOINED;
        }
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }

    public void setJoinedAt(Instant joinedAt) {
        this.joinedAt = joinedAt;
    }

    public Instant getLeftAt() {
        return leftAt;
    }

    public void setLeftAt(Instant leftAt) {
        this.leftAt = leftAt;
    }

    public ConnectionStatus getConnectionStatus() {
        return connectionStatus;
    }

    public void setConnectionStatus(ConnectionStatus connectionStatus) {
        this.connectionStatus = connectionStatus;
    }
}
