package com.dics.service;

import java.time.Instant;

/**
 * RAM mirror of one diagram's live document (master v1.2 §12.2).
 * The Node sidecar owns the canonical Y.Doc; this Spring-side mirror holds the
 * last content/seq pushed through the internal persist-state callback and the
 * STOMP fallback path, plus flush bookkeeping. All mutations happen under the
 * per-diagram lock held by {@link LiveDocumentStore}.
 */
public class LiveDocument {

    private final String diagramId;
    private String contentJson;
    private long serverSeq;
    private long lastFlushedSeq;
    private boolean dirty;
    private Instant lastChangedAt;
    private Instant lastSnapshotAt;
    private long lastSnapshotSeq;
    private boolean snapshotDue;
    private String lastEditorUserId;
    /** serverSeq + content hash captured when the current ACTIVE session began (final-flush change check). */
    private long sessionStartSeq = -1L;
    private String sessionStartHash;

    public LiveDocument(String diagramId, String contentJson, long serverSeq, long lastFlushedSeq) {
        this.diagramId = diagramId;
        this.contentJson = contentJson;
        this.serverSeq = serverSeq;
        this.lastFlushedSeq = lastFlushedSeq;
    }

    /** Apply an accepted transaction: advance seq, mark dirty for debounced flush. Caller holds the lock. */
    public void applyAccepted(String newContent, long newSeq, String editorUserId) {
        this.contentJson = newContent;
        this.serverSeq = newSeq;
        this.dirty = true;
        this.lastChangedAt = Instant.now();
        this.lastEditorUserId = editorUserId;
    }

    public void markFlushed(long flushedSeq) {
        this.lastFlushedSeq = flushedSeq;
        if (this.serverSeq == flushedSeq) {
            this.dirty = false;
        }
    }

    public void markSnapshotted(long snapshotSeq) {
        this.lastSnapshotSeq = snapshotSeq;
        this.lastSnapshotAt = Instant.now();
        this.snapshotDue = false;
    }

    public void markSessionStart(long seq, String contentHash) {
        if (this.sessionStartSeq < 0) {
            this.sessionStartSeq = seq;
            this.sessionStartHash = contentHash;
        }
    }

    public boolean hasChangedSinceSessionStart() {
        if (sessionStartSeq < 0) {
            return serverSeq != lastFlushedSeq;
        }
        if (serverSeq != sessionStartSeq) {
            return true;
        }
        String nowHash = DiagramContentHelper.hashContent(contentJson);
        return sessionStartHash != null && !sessionStartHash.equals(nowHash);
    }

    public String getDiagramId() {
        return diagramId;
    }

    public String getContentJson() {
        return contentJson;
    }

    public void setContentJson(String contentJson) {
        this.contentJson = contentJson;
    }

    public long getServerSeq() {
        return serverSeq;
    }

    public void setServerSeq(long serverSeq) {
        this.serverSeq = serverSeq;
    }

    public long getLastFlushedSeq() {
        return lastFlushedSeq;
    }

    public void setLastFlushedSeq(long lastFlushedSeq) {
        this.lastFlushedSeq = lastFlushedSeq;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void setDirty(boolean dirty) {
        this.dirty = dirty;
    }

    public Instant getLastChangedAt() {
        return lastChangedAt;
    }

    public void setLastChangedAt(Instant lastChangedAt) {
        this.lastChangedAt = lastChangedAt;
    }

    public Instant getLastSnapshotAt() {
        return lastSnapshotAt;
    }

    public void setLastSnapshotAt(Instant lastSnapshotAt) {
        this.lastSnapshotAt = lastSnapshotAt;
    }

    public long getLastSnapshotSeq() {
        return lastSnapshotSeq;
    }

    public void setLastSnapshotSeq(long lastSnapshotSeq) {
        this.lastSnapshotSeq = lastSnapshotSeq;
    }

    public boolean isSnapshotDue() {
        return snapshotDue;
    }

    public void setSnapshotDue(boolean snapshotDue) {
        this.snapshotDue = snapshotDue;
    }

    public String getLastEditorUserId() {
        return lastEditorUserId;
    }

    public void setLastEditorUserId(String lastEditorUserId) {
        this.lastEditorUserId = lastEditorUserId;
    }

    public long getSessionStartSeq() {
        return sessionStartSeq;
    }

    public void setSessionStartSeq(long sessionStartSeq) {
        this.sessionStartSeq = sessionStartSeq;
    }

    public String getSessionStartHash() {
        return sessionStartHash;
    }

    public void setSessionStartHash(String sessionStartHash) {
        this.sessionStartHash = sessionStartHash;
    }
}
