package com.dics.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Marks live documents due for a temp snapshot every 5s (master §7.7).
 * Timer only marks due; {@link FlushScheduler#writeTempSnapshot} performs the
 * single DB write. Temp snapshots are DB-persisted (RAM-only recovery is
 * forbidden) and are NOT DiagramVersions.
 */
@Component
public class SnapshotScheduler {

    public static final long SNAPSHOT_INTERVAL_MS = 5000L;

    private final LiveDocumentStore liveDocumentStore;
    private final FlushScheduler flushScheduler;

    public SnapshotScheduler(LiveDocumentStore liveDocumentStore, FlushScheduler flushScheduler) {
        this.liveDocumentStore = liveDocumentStore;
        this.flushScheduler = flushScheduler;
    }

    @Scheduled(fixedDelay = 1000L)
    public void tick() {
        Instant now = Instant.now();
        for (LiveDocument doc : liveDocumentStore.snapshotAll()) {
            Instant last = doc.getLastSnapshotAt();
            boolean due = last == null
                    || Duration.between(last, now).toMillis() >= SNAPSHOT_INTERVAL_MS;
            if (due && (doc.isDirty() || doc.getServerSeq() != doc.getLastSnapshotSeq())) {
                doc.setSnapshotDue(true);
                flushScheduler.writeTempSnapshot(doc.getDiagramId());
            }
        }
    }
}
