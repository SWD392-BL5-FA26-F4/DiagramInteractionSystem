package com.dics.service;

import com.dics.entity.DiagramVersion;
import com.dics.entity.SessionStatus;
import com.dics.entity.VersionSource;
import com.dics.repository.DiagramRepository;
import com.dics.repository.DiagramSessionRepository;
import com.dics.repository.DiagramVersionRepository;
import com.dics.repository.SessionParticipantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Grace sweeper (master §7.9, DEC-06): when the last participant leaves the
 * session stays ACTIVE for the grace window (2 min, lastActiveAt). Rejoin/activity
 * resets the timer and reuses the same session/LiveDocument. At expiry with zero
 * participants: final flush -> at most one FINAL_FLUSH DiagramVersion (only if
 * content changed vs session start) -> clear temp snapshot -> ENDED -> evict.
 * Idempotent via UNIQUE(final_flush_session_id); a rerun creates nothing.
 */
@Component
public class SessionGraceSweeper {

    private static final Logger log = LoggerFactory.getLogger(SessionGraceSweeper.class);

    private final DiagramSessionRepository diagramSessionRepository;
    private final SessionParticipantRepository sessionParticipantRepository;
    private final DiagramRepository diagramRepository;
    private final DiagramVersionRepository diagramVersionRepository;
    private final LiveDocumentStore liveDocumentStore;
    private final FlushScheduler flushScheduler;
    private final PresenceService presenceService;
    private final MetricsService metricsService;
    private final TransactionTemplate transactionTemplate;
    private final long graceSeconds;

    public SessionGraceSweeper(DiagramSessionRepository diagramSessionRepository,
                               SessionParticipantRepository sessionParticipantRepository,
                               DiagramRepository diagramRepository,
                               DiagramVersionRepository diagramVersionRepository,
                               LiveDocumentStore liveDocumentStore,
                               FlushScheduler flushScheduler,
                               PresenceService presenceService,
                               MetricsService metricsService,
                               PlatformTransactionManager transactionManager,
                               @Value("${app.grace.seconds:120}") long graceSeconds) {
        this.diagramSessionRepository = diagramSessionRepository;
        this.sessionParticipantRepository = sessionParticipantRepository;
        this.diagramRepository = diagramRepository;
        this.diagramVersionRepository = diagramVersionRepository;
        this.liveDocumentStore = liveDocumentStore;
        this.flushScheduler = flushScheduler;
        this.presenceService = presenceService;
        this.metricsService = metricsService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.graceSeconds = Math.max(1, graceSeconds);
    }

    @Scheduled(fixedDelayString = "${app.grace.scan-ms:10000}")
    public void sweep() {
        Instant cutoff = Instant.now().minus(Duration.ofSeconds(graceSeconds));
        List<com.dics.entity.DiagramSession> candidates =
                diagramSessionRepository.findByStatusAndLastActiveAtBefore(SessionStatus.ACTIVE, cutoff);
        for (var session : candidates) {
            try {
                finalizeIfExpired(session.getId());
            } catch (RuntimeException ex) {
                log.warn("Grace finalize failed for session {}: {}", session.getId(), ex.getMessage());
            }
        }
    }

    /** Force-finalize (owner-end path). Returns true when the session is ENDED. */
    public boolean forceFinalize(String diagramId) {
        return diagramSessionRepository.findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE)
                .map(s -> finalizeSession(s.getId()))
                .orElse(true);
    }

    private void finalizeIfExpired(String sessionId) {
        var sessionOpt = diagramSessionRepository.findById(sessionId);
        if (sessionOpt.isEmpty()) {
            return;
        }
        var session = sessionOpt.get();
        if (session.getStatus() != SessionStatus.ACTIVE) {
            return;
        }
        long activeCount = sessionParticipantRepository.countBySessionIdAndLeftAtIsNull(sessionId);
        if (activeCount > 0) {
            return; // still has participants; grace does not apply
        }
        if (session.getLastActiveAt() != null
                && session.getLastActiveAt().isAfter(Instant.now().minus(Duration.ofSeconds(graceSeconds)))) {
            return; // within grace window
        }
        finalizeSession(sessionId);
    }

    private boolean finalizeSession(String sessionId) {
        var sessionOpt = diagramSessionRepository.findById(sessionId);
        if (sessionOpt.isEmpty()) {
            return true;
        }
        var session = sessionOpt.get();
        if (session.getStatus() != SessionStatus.ACTIVE) {
            return true; // already finalized (idempotent rerun)
        }
        String diagramId = session.getDiagramId();

        // 1) Flush remainder under the diagram lock (FlushScheduler is the single writer).
        flushScheduler.flushDiagram(diagramId);

        LiveDocument doc = liveDocumentStore.peek(diagramId).orElse(null);
        boolean changed = doc != null && doc.hasChangedSinceSessionStart();

        // 2) Create at most one FINAL_FLUSH version, only if content changed.
        if (changed && diagramVersionRepository
                .findBySessionIdAndSource(sessionId, VersionSource.FINAL_FLUSH).isEmpty()) {
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    var freshSession = diagramSessionRepository.findById(sessionId).orElseThrow();
                    if (freshSession.getStatus() != SessionStatus.ACTIVE) {
                        return;
                    }
                    var diagram = diagramRepository.findById(diagramId).orElseThrow();
                    int next = diagramVersionRepository.findMaxVersionNumber(diagramId).orElse(0) + 1;
                    String createdBy = resolveFinalFlushCreator(sessionId, diagram.getOwnerId());
                    var version = new DiagramVersion(diagramId, next, diagram.getContent(), createdBy,
                            "Final flush at session end");
                    version.setSessionId(sessionId);
                    version.setServerSeq(diagram.getServerSeq());
                    version.setSource(VersionSource.FINAL_FLUSH);
                    var saved = diagramVersionRepository.saveAndFlush(version);
                    diagram.setCurrentVersionId(saved.getId());
                    diagram.touch();
                    diagramRepository.save(diagram);
                });
            } catch (DataIntegrityViolationException ex) {
                // UNIQUE(final_flush_session_id) hit: another finalize already sealed this session.
                log.info("FINAL_FLUSH already exists for session {} (idempotent finalize)", sessionId);
            }
        }

        // 3) Clear temp snapshot + mark ENDED, then evict RAM mirror. Only after flush.
        transactionTemplate.executeWithoutResult(status -> {
            var fresh = diagramSessionRepository.findById(sessionId).orElseThrow();
            if (fresh.getStatus() == SessionStatus.ACTIVE) {
                fresh.setTempSnapshot(null);
                fresh.setStatus(SessionStatus.ENDED);
                fresh.setEndedAt(Instant.now());
                diagramSessionRepository.save(fresh);
            }
        });
        liveDocumentStore.withLock(diagramId, () -> {
            liveDocumentStore.evictIfCleanAndEnded(diagramId);
            return null;
        });
        metricsService.clearFlushLag(diagramId);
        metricsService.incEviction("grace-finalize");
        presenceService.broadcastPresence(diagramId);
        return true;
    }

    private String resolveFinalFlushCreator(String sessionId, String ownerId) {
        // Last editor before leave, else session creator (earliest participant), else owner.
        LiveDocument doc = liveDocumentStore.peek(sessionDiagramId(sessionId)).orElse(null);
        if (doc != null && doc.getLastEditorUserId() != null) {
            return doc.getLastEditorUserId();
        }
        var participants = sessionParticipantRepository.findBySessionIdOrderByJoinedAtAsc(sessionId);
        if (!participants.isEmpty()) {
            return participants.get(0).getUserId();
        }
        return ownerId;
    }

    private String sessionDiagramId(String sessionId) {
        return diagramSessionRepository.findById(sessionId).map(s -> s.getDiagramId()).orElse(null);
    }

    public long getGraceSeconds() {
        return graceSeconds;
    }
}
