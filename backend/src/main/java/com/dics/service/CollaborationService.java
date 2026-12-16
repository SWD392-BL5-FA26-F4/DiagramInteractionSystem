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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Collaboration sessions (master v1.2 §7.9, DEC-06/09, STD-01/02/03).
 * Exactly one ACTIVE session per diagram (DB UNIQUE on generated active_diagram_id).
 * When the last participant leaves, the session STAYS ACTIVE through the grace
 * window (lastActiveAt) so a quick rejoin reuses the same session/LiveDocument;
 * only {@link SessionGraceSweeper} finalizes (flush -> <=1 FINAL_FLUSH -> ENDED).
 * Rejoining after Left creates a NEW participant record (STD-02).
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
    private final LiveDocumentStore liveDocumentStore;
    private final SessionGraceSweeper sessionGraceSweeper;

    public CollaborationService(DiagramRepository diagramRepository,
                                DiagramSessionRepository diagramSessionRepository,
                                SessionParticipantRepository sessionParticipantRepository,
                                PermissionChecker permissionChecker,
                                PresenceService presenceService,
                                UserRepository userRepository,
                                LiveDocumentStore liveDocumentStore,
                                SessionGraceSweeper sessionGraceSweeper) {
        this.diagramRepository = diagramRepository;
        this.diagramSessionRepository = diagramSessionRepository;
        this.sessionParticipantRepository = sessionParticipantRepository;
        this.permissionChecker = permissionChecker;
        this.presenceService = presenceService;
        this.userRepository = userRepository;
        this.liveDocumentStore = liveDocumentStore;
        this.sessionGraceSweeper = sessionGraceSweeper;
    }

    public SessionParticipant joinSession(String userId, String diagramId) {
        permissionChecker.assertAuthenticated(userId);
        Diagram diagram = diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found: " + diagramId));
        permissionChecker.assertCanView(userId, diagram);
        EffectiveRole role = permissionChecker.resolveEffectiveRole(userId, diagram)
                .orElseThrow(() -> ApiException.forbidden("You do not have permission to join this diagram session"));
        DiagramSession session = getOrCreateActiveSession(diagramId);
        // Rejoin/activity inside grace reuses the same session + live document.
        session.touchActivity();
        diagramSessionRepository.save(session);
        liveDocumentStore_with_session_start(diagramId);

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

    private void liveDocumentStore_with_session_start(String diagramId) {
        // Cold-load (or reuse resident) LiveDocument so RAM seq is seeded from DB authoritatively.
        liveDocumentStore.withLock(diagramId, () -> liveDocumentStore.loadOrCreate(diagramId));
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
        // Grace: do NOT end the session here. Heartbeat reset; sweeper finalizes after grace.
        session.touchActivity();
        diagramSessionRepository.save(session);
        presenceService.broadcastPresence(diagramId);
    }

    public void markConnected(String userId, String diagramId) {
        getActiveSession(diagramId).ifPresent(session -> {
            sessionParticipantRepository
                    .findBySessionIdAndUserIdAndLeftAtIsNull(session.getId(), userId)
                    .ifPresent(p -> {
                        if (p.getConnectionStatus() == ConnectionStatus.JOINED
                                || p.getConnectionStatus() == ConnectionStatus.DISCONNECTED) {
                            p.setConnectionStatus(ConnectionStatus.CONNECTED);
                            sessionParticipantRepository.save(p);
                        }
                    });
            session.touchActivity();
            diagramSessionRepository.save(session);
        });
        presenceService.broadcastPresence(diagramId);
    }

    public void markDisconnected(String userId, String diagramId) {
        getActiveSession(diagramId).ifPresent(session -> {
            sessionParticipantRepository
                    .findBySessionIdAndUserIdAndLeftAtIsNull(session.getId(), userId)
                    .ifPresent(p -> {
                        if (p.getConnectionStatus() == ConnectionStatus.CONNECTED
                                || p.getConnectionStatus() == ConnectionStatus.JOINED) {
                            p.setConnectionStatus(ConnectionStatus.DISCONNECTED);
                            sessionParticipantRepository.save(p);
                        }
                    });
            session.touchActivity();
            diagramSessionRepository.save(session);
        });
        presenceService.broadcastPresence(diagramId);
    }

    public void forceLeaveUserFromDiagram(String userId, String diagramId) {
        permissionChecker.evictMembership(diagramId, userId);
        leaveSession(userId, diagramId);
    }

    public Optional<DiagramSession> getActiveSession(String diagramId) {
        return diagramSessionRepository.findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE);
    }

    /** {serverSeq, lastFlushedSeq} authoritative snapshot for JOIN responses. */
    public long[] joinSeqSnapshot(String diagramId) {
        return liveDocumentStore.withLock(diagramId, () -> {
            var doc = liveDocumentStore.loadOrCreate(diagramId);
            return new long[]{doc.getServerSeq(), doc.getLastFlushedSeq()};
        });
    }

    public List<SessionParticipant> listActiveParticipants(String diagramId) {
        return getActiveSession(diagramId)
                .map(session -> sessionParticipantRepository
                        .findBySessionIdOrderByJoinedAtAsc(session.getId()).stream()
                        .filter(p -> p.getLeftAt() == null)
                        .toList())
                .orElse(List.of());
    }

    /** Owner end: force final flush first, then ENDED (via grace sweeper finalize). */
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
        });
        // Final flush remainder + at most one FINAL_FLUSH + ENDED happen inside the sweeper finalize.
        sessionGraceSweeper.forceFinalize(diagramId);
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
        Optional<DiagramSession> existing = diagramSessionRepository
                .findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE);
        if (existing.isPresent()) {
            return existing.get();
        }
        try {
            DiagramSession s = new DiagramSession(diagramId, SessionStatus.ACTIVE, Instant.now());
            s.touchActivity();
            return diagramSessionRepository.saveAndFlush(s);
        } catch (DataIntegrityViolationException ex) {
            // Lost the create race: UNIQUE(active_diagram_id) rejected ours; reuse the winner.
            return diagramSessionRepository.findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE)
                    .orElseThrow(() -> ex);
        }
    }
}
