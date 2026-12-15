package com.dics.service;

import com.dics.dto.CollaborationDtos;
import com.dics.entity.ConnectionStatus;
import com.dics.entity.DiagramSession;
import com.dics.entity.SessionParticipant;
import com.dics.entity.SessionStatus;
import com.dics.repository.DiagramSessionRepository;
import com.dics.repository.SessionParticipantRepository;
import com.dics.repository.UserRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class PresenceService {

    private final SessionParticipantRepository sessionParticipantRepository;
    private final DiagramSessionRepository diagramSessionRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public PresenceService(SessionParticipantRepository sessionParticipantRepository,
                           DiagramSessionRepository diagramSessionRepository,
                           UserRepository userRepository,
                           SimpMessagingTemplate messagingTemplate) {
        this.sessionParticipantRepository = sessionParticipantRepository;
        this.diagramSessionRepository = diagramSessionRepository;
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
    }

    public List<CollaborationDtos.ParticipantDto> getPresence(String diagramId) {
        Optional<DiagramSession> active = diagramSessionRepository
                .findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE);
        if (active.isEmpty()) {
            return List.of();
        }
        List<SessionParticipant> participants = sessionParticipantRepository
                .findBySessionIdOrderByJoinedAtAsc(active.get().getId());
        return participants.stream()
                .filter(p -> p.getLeftAt() == null)
                .filter(p -> p.getConnectionStatus() == ConnectionStatus.JOINED
                        || p.getConnectionStatus() == ConnectionStatus.CONNECTED
                        || p.getConnectionStatus() == ConnectionStatus.DISCONNECTED)
                .map(p -> CollaborationDtos.ParticipantDto.from(p,
                        userRepository.findById(p.getUserId()).orElse(null)))
                .toList();
    }

    public void broadcastPresence(String diagramId) {
        messagingTemplate.convertAndSend(
                "/topic/diagrams/" + diagramId + "/presence", getPresence(diagramId));
    }
}
