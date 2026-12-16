package com.dics.service;

import com.dics.common.ApiException;
import com.dics.entity.Diagram;
import com.dics.entity.DiagramSession;
import com.dics.entity.SessionStatus;
import com.dics.repository.DiagramRepository;
import com.dics.repository.DiagramSessionRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Registry of live documents + per-diagram locks (master v1.2 §12.2).
 * Canonical chain executes under the diagram lock: authz -> apply to RAM ->
 * assign serverSeq -> ring-buffer -> broadcast before release. DB-transaction
 * afterCommit is never used for op broadcast (RAM commit point only).
 * Cold-load overlays the DB-persisted temp snapshot iff
 * {@code lastSnapshotSeq > lastFlushedSeq} and re-seeds serverSeq authoritatively.
 */
@Component
public class LiveDocumentStore {

    private final DiagramRepository diagramRepository;
    private final DiagramSessionRepository diagramSessionRepository;
    private final ConcurrentHashMap<String, LiveDocument> documents = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    public LiveDocumentStore(DiagramRepository diagramRepository,
                             DiagramSessionRepository diagramSessionRepository) {
        this.diagramRepository = diagramRepository;
        this.diagramSessionRepository = diagramSessionRepository;
    }

    public ReentrantLock lockFor(String diagramId) {
        return locks.computeIfAbsent(diagramId, k -> new ReentrantLock());
    }

    /** Run {@code action} under the per-diagram lock and return its result. */
    public <T> T withLock(String diagramId, java.util.function.Supplier<T> action) {
        ReentrantLock lock = lockFor(diagramId);
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    public Optional<LiveDocument> peek(String diagramId) {
        return Optional.ofNullable(documents.get(diagramId));
    }

    public boolean isLive(String diagramId) {
        return documents.containsKey(diagramId);
    }

    /**
     * Load (or return the resident) live document. Caller should hold the diagram lock.
     * Cold-load rule: content = tempSnapshot if lastSnapshotSeq > lastFlushedSeq else Diagram.content;
     * serverSeq re-seeded from Diagram.serverSeq (authoritative, persisted).
     */
    @Transactional(readOnly = true)
    public LiveDocument loadOrCreate(String diagramId) {
        LiveDocument existing = documents.get(diagramId);
        if (existing != null) {
            return existing;
        }
        Diagram diagram = diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found: " + diagramId));
        String content = diagram.getContent();
        long flushedSeq = diagram.getLastFlushedSeq();
        long seq = diagram.getServerSeq();

        Optional<DiagramSession> active = diagramSessionRepository
                .findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE);
        if (active.isPresent()) {
            DiagramSession session = active.get();
            if (session.getTempSnapshot() != null
                    && session.getLastSnapshotSeq() > flushedSeq) {
                content = session.getTempSnapshot();
                seq = Math.max(seq, session.getLastSnapshotSeq());
            }
        }
        LiveDocument doc = new LiveDocument(diagramId, content, seq, flushedSeq);
        doc.markSessionStart(seq, DiagramContentHelper.hashContent(content));
        documents.put(diagramId, doc);
        return doc;
    }

    public void put(LiveDocument doc) {
        if (doc != null) {
            documents.put(doc.getDiagramId(), doc);
        }
    }

    /** Evict only after final flush + ENDED (clean RAM state). Caller holds the lock. */
    public void evictIfCleanAndEnded(String diagramId) {
        LiveDocument doc = documents.get(diagramId);
        if (doc == null) {
            return;
        }
        boolean ended = diagramSessionRepository
                .findByDiagramIdAndStatus(diagramId, SessionStatus.ACTIVE).isEmpty();
        if (ended && !doc.isDirty() && doc.getServerSeq() == doc.getLastFlushedSeq()) {
            documents.remove(diagramId);
        }
    }

    public void evict(String diagramId) {
        documents.remove(diagramId);
    }

    /** Snapshot copy for scheduler scans (FlushScheduler/SnapshotScheduler). */
    public java.util.List<LiveDocument> snapshotAll() {
        return new java.util.ArrayList<>(documents.values());
    }
}
