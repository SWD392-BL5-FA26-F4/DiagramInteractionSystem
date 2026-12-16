package com.dics.service;

import com.dics.entity.Diagram;
import com.dics.entity.DiagramSession;
import com.dics.entity.SessionStatus;
import com.dics.repository.DiagramRepository;
import com.dics.repository.DiagramSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sole writer of {@code Diagram.content} (master §7.6, BR-20): debounced flush
 * (default 500ms, validated 250-1000ms) serializes the RAM LiveDocument into the
 * DB under the per-diagram lock with @Version optimistic-lock retry (3-5).
 * Single-flight per diagram. Advances lastFlushedSeq/flushedAt + session flushedSeq
 * atomically. Exhaustion leaves the diagram dirty in RAM (never drops the op).
 * Transaction callbacks here only notify flush completion — never op broadcast.
 * After a successful DB write the service broadcasts a FLUSHED status frame to
 * {@code /topic/diagrams/{id}/system} (flush-lag indicator for clients).
 */
@Component
public class FlushScheduler {

    private static final Logger log = LoggerFactory.getLogger(FlushScheduler.class);

    private final LiveDocumentStore liveDocumentStore;
    private final DiagramRepository diagramRepository;
    private final DiagramSessionRepository diagramSessionRepository;
    private final MetricsService metricsService;
    private final SimpMessagingTemplate messagingTemplate;
    private final TransactionTemplate transactionTemplate;
    private final int debounceMs;
    private final int maxRetries;
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

    public FlushScheduler(LiveDocumentStore liveDocumentStore,
                          DiagramRepository diagramRepository,
                          DiagramSessionRepository diagramSessionRepository,
                          MetricsService metricsService,
                          @Lazy SimpMessagingTemplate messagingTemplate,
                          PlatformTransactionManager transactionManager,
                          @Value("${app.flush.debounce-ms:500}") int debounceMs,
                          @Value("${app.flush.max-retries:4}") int maxRetries) {
        this.liveDocumentStore = liveDocumentStore;
        this.diagramRepository = diagramRepository;
        this.diagramSessionRepository = diagramSessionRepository;
        this.metricsService = metricsService;
        this.messagingTemplate = messagingTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.debounceMs = Math.max(250, Math.min(1000, debounceMs));
        this.maxRetries = Math.max(1, Math.min(5, maxRetries));
    }

    /** Mark a document dirty and schedule its debounced flush (op path; no DB write here). */
    public void scheduleFlush(String diagramId) {
        liveDocumentStore.peek(diagramId).ifPresent(doc -> doc.setDirty(true));
    }

    @Scheduled(fixedDelayString = "${app.flush.scan-ms:250}")
    public void scanDueFlushes() {
        Instant now = Instant.now();
        for (LiveDocument doc : liveDocumentStore.snapshotAll()) {
            if (!doc.isDirty()) {
                continue;
            }
            Instant lastChanged = doc.getLastChangedAt();
            if (lastChanged != null && Duration.between(lastChanged, now).toMillis() < debounceMs) {
                continue;
            }
            flushDiagram(doc.getDiagramId());
        }
    }

    /** Flush now (final-flush / owner-end paths). Returns true if DB is caught up with RAM seq. */
    public boolean flushDiagram(String diagramId) {
        if (!inFlight.add(diagramId)) {
            return false; // single-flight: another flush for this diagram is running
        }
        try {
            boolean flushed = liveDocumentStore.withLock(diagramId, () -> flushUnderLock(diagramId));
            if (flushed) {
                broadcastFlushed(diagramId);
            }
            return flushed;
        } finally {
            inFlight.remove(diagramId);
        }
    }

    /** Flush-completion status frame (NOT an op broadcast): clients watch flush lag here. */
    private void broadcastFlushed(String diagramId) {
        try {
            liveDocumentStore.peek(diagramId).ifPresent(doc -> {
                messagingTemplate.convertAndSend(
                        "/topic/diagrams/" + diagramId + "/system",
                        java.util.Map.of(
                                "type", "FLUSHED",
                                "serverSeq", doc.getServerSeq(),
                                "lastFlushedSeq", doc.getLastFlushedSeq(),
                                "flushedAt", Instant.now().toString()));
            });
        } catch (Exception ex) {
            log.debug("FLUSHED broadcast skipped for diagram {}: {}", diagramId, ex.getMessage());
        }
    }

    private boolean flushUnderLock(String diagramId) {
        LiveDocument doc = liveDocumentStore.peek(diagramId).orElse(null);
        if (doc == null || doc.getServerSeq() == doc.getLastFlushedSeq()) {
            return true;
        }
        String contentToWrite = doc.getContentJson();
        long seqToWrite = doc.getServerSeq();

        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    Diagram diagram = diagramRepository.findById(diagramId).orElseThrow();
                    diagram.setContent(contentToWrite);
                    diagram.setServerSeq(seqToWrite);
                    diagram.setLastFlushedSeq(seqToWrite);
                    diagram.setFlushedAt(Instant.now());
                    diagram.touch();
                    diagramRepository.saveAndFlush(diagram);

                    diagramSessionRepository
                            .findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE)
                            .ifPresent(session -> {
                                session.setFlushedSeq(seqToWrite);
                                session.setFlushedAt(Instant.now());
                                session.setTempSnapshot(null);
                                diagramSessionRepository.save(session);
                            });
                });
                doc.markFlushed(seqToWrite);
                metricsService.setFlushLag(diagramId, doc.getServerSeq() - doc.getLastFlushedSeq());
                return doc.getServerSeq() == doc.getLastFlushedSeq();
            } catch (OptimisticLockingFailureException ex) {
                metricsService.incVersionRetry();
                if (attempt == maxRetries) {
                    log.warn("Flush exhausted @Version retries for diagram {} at seq {} (stays dirty in RAM)",
                            diagramId, seqToWrite);
                    return false;
                }
                sleepBackoff(attempt);
            }
        }
        return false;
    }

    /** Write the DB-persisted temp snapshot (SnapshotScheduler path, §7.7). Never a DiagramVersion. */
    public boolean writeTempSnapshot(String diagramId) {
        return liveDocumentStore.withLock(diagramId, () -> {
            LiveDocument doc = liveDocumentStore.peek(diagramId).orElse(null);
            if (doc == null) {
                return false;
            }
            Optional<DiagramSession> session = diagramSessionRepository
                    .findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE);
            if (session.isEmpty()) {
                return false;
            }
            String snapshot = doc.getContentJson();
            long seq = doc.getServerSeq();
            transactionTemplate.executeWithoutResult(status -> {
                DiagramSession s = session.get();
                s.setTempSnapshot(snapshot);
                s.setLastSnapshotSeq(seq);
                s.setLastSnapshotAt(Instant.now());
                diagramSessionRepository.save(s);
            });
            doc.markSnapshotted(seq);
            return true;
        });
    }

    public Optional<DiagramSession> activeSession(String diagramId) {
        return diagramSessionRepository.findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE);
    }

    private void sleepBackoff(int attempt) {
        try {
            Thread.sleep(Math.min(200L, 25L * attempt));
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    public int getDebounceMs() {
        return debounceMs;
    }
}
