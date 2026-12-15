package com.dics.service;

import com.dics.common.ApiException;
import com.dics.dto.CollaborationDtos;
import com.dics.entity.ConnectionStatus;
import com.dics.entity.Diagram;
import com.dics.entity.DiagramSession;
import com.dics.entity.EffectiveRole;
import com.dics.entity.SessionParticipant;
import com.dics.entity.SessionStatus;
import com.dics.repository.DiagramRepository;
import com.dics.repository.DiagramSessionRepository;
import com.dics.repository.SessionParticipantRepository;
import com.dics.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Collaboration sessions (M4, BR-12..16, DEC-06/09, STD-01/02/03).
 * Exactly one ACTIVE session per diagram (DEC-06). Rejoining after Left
 * creates a NEW participant record (STD-02). Session ends when last
 * participant leaves or owner ends it (STD-01).
 */
@Service
@Transactional
public class CollaborationService {

    private final DiagramRepository diagramRepository;
    private final DiagramSessionRepository diagramSessionRepository;
    private final SessionParticipantRepository sessionParticipantRepository;
    private final PermissionChecker permissionChecker;
    private final PresenceService presenceService;
    private final UserRepository userRepository;

    public CollaborationService(DiagramRepository diagramRepository,
                                DiagramSessionRepository diagramSessionRepository,
                                SessionParticipantRepository sessionParticipantRepository,
                                PermissionChecker permissionChecker,
                                PresenceService presenceService,
                                UserRepository userRepository) {
        this.diagramRepository = diagramRepository;
        this.diagramSessionRepository = diagramSessionRepository;
        this.sessionParticipantRepository = sessionParticipantRepository;
        this.permissionChecker = permissionChecker;
        this.presenceService = presenceService;
        this.userRepository = userRepository;
    }

    public SessionParticipant joinSession(String userId, String diagramId) {
        permissionChecker.assertAuthenticated(userId);
        Diagram diagram = diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found: " + diagramId));
        permissionChecker.assertCanView(userId, diagram);
        EffectiveRole role = permissionChecker.resolveEffectiveRole(userId, diagram)
                .orElseThrow(() -> ApiException.forbidden("You do not have permission to join this diagram session"));
        DiagramSession session = getOrCreateActiveSession(diagramId);
        Optional<SessionParticipant> existing = sessionParticipantRepository
                .findBySessionIdAndUserIdAndLeftAtIsNull(session.getId(), userId);
        SessionParticipant participant;
        if (existing.isPresent()) {
            participant = existing.get();
            participant.setConnectionStatus(ConnectionStatus.JOINED);
            participant.setRole(role.name());
        } else {
            participant = new SessionParticipant(session.getId(), userId, role.name(),
                    ConnectionStatus.JOINED);
            participant.setJoinedAt(Instant.now());
        }
        participant = sessionParticipantRepository.save(participant);
        presenceService.broadcastPresence(diagramId);
        return participant;
    }

    public void leaveSession(String userId, String diagramId) {
        Optional<DiagramSession> sessionOpt = getActiveSession(diagramId);
        if (sessionOpt.isEmpty()) {
            return;
        }
        DiagramSession session = sessionOpt.get();
        sessionParticipantRepository
                .findBySessionIdAndUserIdAndLeftAtIsNull(session.getId(), userId)
                .ifPresent(p -> {
                    p.setLeftAt(Instant.now());
                    p.setConnectionStatus(ConnectionStatus.LEFT);
                    sessionParticipantRepository.save(p);
                });
        endSessionIfEmpty(session);
        presenceService.broadcastPresence(diagramId);
    }

    public void markConnected(String userId, String diagramId) {
        getActiveSession(diagramId).ifPresent(session ->
                sessionParticipantRepository
                        .findBySessionIdAndUserIdAndLeftAtIsNull(session.getId(), userId)
                        .ifPresent(p -> {
                            if (p.getConnectionStatus() == ConnectionStatus.JOINED
                                    || p.getConnectionStatus() == ConnectionStatus.DISCONNECTED) {
                                p.setConnectionStatus(ConnectionStatus.CONNECTED);
                                sessionParticipantRepository.save(p);
                            }
                        }));
        presenceService.broadcastPresence(diagramId);
    }

    public void markDisconnected(String userId, String diagramId) {
        getActiveSession(diagramId).ifPresent(session ->
                sessionParticipantRepository
                        .findBySessionIdAndUserIdAndLeftAtIsNull(session.getId(), userId)
                        .ifPresent(p -> {
                            if (p.getConnectionStatus() == ConnectionStatus.CONNECTED
                                    || p.getConnectionStatus() == ConnectionStatus.JOINED) {
                                p.setConnectionStatus(ConnectionStatus.DISCONNECTED);
                                sessionParticipantRepository.save(p);
                            }
                        }));
        presenceService.broadcastPresence(diagramId);
    }

    public void forceLeaveUserFromDiagram(String userId, String diagramId) {
        leaveSession(userId, diagramId);
    }

    public Optional<DiagramSession> getActiveSession(String diagramId) {
        return diagramSessionRepository.findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE);
    }

    public List<SessionParticipant> listActiveParticipants(String diagramId) {
        return getActiveSession(diagramId)
                .map(session -> sessionParticipantRepository
                        .findBySessionIdOrderByJoinedAtAsc(session.getId()).stream()
                        .filter(p -> p.getLeftAt() == null)
                        .toList())
                .orElse(List.of());
    }

    public void endSessionByOwner(String userId, String diagramId) {
        Diagram diagram = diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found: " + diagramId));
        permissionChecker.assertOwner(userId, diagram);
        getActiveSession(diagramId).ifPresent(session -> {
            Instant now = Instant.now();
            sessionParticipantRepository.findBySessionIdOrderByJoinedAtAsc(session.getId())
                    .stream()
                    .filter(p -> p.getLeftAt() == null)
                    .forEach(p -> {
                        p.setLeftAt(now);
                        p.setConnectionStatus(ConnectionStatus.LEFT);
                        sessionParticipantRepository.save(p);
                    });
            session.setStatus(SessionStatus.ENDED);
            session.setEndedAt(now);
            diagramSessionRepository.save(session);
        });
        presenceService.broadcastPresence(diagramId);
    }

    public CollaborationDtos.SessionDto toSessionDto(DiagramSession session) {
        return toSessionDto(session, false);
    }

    public CollaborationDtos.SessionDto toSessionDto(DiagramSession session, boolean includeAll) {
        if (session == null) {
            return null;
        }
        List<SessionParticipant> participants = sessionParticipantRepository
                .findBySessionIdOrderByJoinedAtAsc(session.getId());
        boolean showAll = includeAll || session.getStatus() == SessionStatus.ENDED;
        List<CollaborationDtos.ParticipantDto> dtos = participants.stream()
                .filter(p -> showAll || p.getLeftAt() == null)
                .map(p -> CollaborationDtos.ParticipantDto.from(p,
                        userRepository.findById(p.getUserId()).orElse(null)))
                .toList();
        return new CollaborationDtos.SessionDto(
                session.getId(),
                session.getDiagramId(),
                session.getStatus() != null ? session.getStatus().name() : null,
                session.getStartedAt(),
                session.getEndedAt(),
                dtos);
    }

    private DiagramSession getOrCreateActiveSession(String diagramId) {
        return diagramSessionRepository.findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE)
                .orElseGet(() -> {
                    DiagramSession s = new DiagramSession(diagramId, SessionStatus.ACTIVE, Instant.now());
                    return diagramSessionRepository.save(s);
                });
    }

    private void endSessionIfEmpty(DiagramSession session) {
        boolean anyActive = sessionParticipantRepository
                .findBySessionIdOrderByJoinedAtAsc(session.getId()).stream()
                .anyMatch(p -> p.getLeftAt() == null);
        if (!anyActive) {
            session.setStatus(SessionStatus.ENDED);
            session.setEndedAt(Instant.now());
            diagramSessionRepository.save(session);
        }
    }
}
