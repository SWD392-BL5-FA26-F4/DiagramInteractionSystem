package com.dics.dto;

import com.dics.entity.SessionParticipant;
import com.dics.entity.User;

import java.time.Instant;
import java.util.List;

public final class CollaborationDtos {

    private CollaborationDtos() {
    }

    public record ParticipantDto(
            String participantId,
            String sessionId,
            String userId,
            String fullName,
            String role,
            String connectionStatus,
            Instant joinedAt,
            Instant leftAt) {

        public static ParticipantDto from(SessionParticipant participant, User user) {
            if (participant == null) {
                return null;
            }
            return new ParticipantDto(
                    participant.getId(),
                    participant.getSessionId(),
                    participant.getUserId(),
                    user != null ? user.getFullName() : null,
                    participant.getRole(),
                    participant.getConnectionStatus() != null
                            ? participant.getConnectionStatus().name()
                            : null,
                    participant.getJoinedAt(),
                    participant.getLeftAt());
        }
    }

    public record SessionDto(
            String sessionId,
            String diagramId,
            String status,
            Instant startedAt,
            Instant endedAt,
            List<ParticipantDto> participants) {
    }

    public record JoinResponse(
            String sessionId,
            String participantId,
            String role,
            String status,
            long serverSeq,
            long lastFlushedSeq) {
    }
}
