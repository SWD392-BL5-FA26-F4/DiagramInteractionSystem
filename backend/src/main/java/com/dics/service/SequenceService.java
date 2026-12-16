package com.dics.service;

import com.dics.websocket.WsMessages;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-diagram serverSeq + replay ring-buffer (master v1.2 §9.2, BR-28..31).
 * Exactly +1 per ACCEPTED transaction, assigned under the diagram lock;
 * rejected transactions never burn a seq and are never broadcast.
 * JOIN {lastSeq}: replay buffered ops with seq > lastSeq if the buffer still
 * covers the gap and the document is resident, else RESYNC_FULL_STATE.
 * Bound is a PROPOSAL (ADR-01): 1000 ops / 10 minutes.
 */
@Component
public class SequenceService {

    public static final int MAX_BUFFER_OPS = 1000;
    public static final long MAX_BUFFER_AGE_MS = 10L * 60L * 1000L;

    private record BufferedOp(WsMessages.OperationMessage op, Instant at) {
    }

    public record ReplayResult(boolean canReplay, java.util.List<WsMessages.OperationMessage> ops) {
    }

    private final ConcurrentHashMap<String, Deque<BufferedOp>> buffers = new ConcurrentHashMap<>();

    /** Next seq = current authoritative seq + 1. Caller holds the diagram lock. */
    public long assignNext(LiveDocument doc, WsMessages.OperationMessage op) {
        long next = doc.getServerSeq() + 1;
        WsMessages.OperationMessage enriched = new WsMessages.OperationMessage(
                op.opId(), op.clientId(), op.type(), op.objectId(), op.object(),
                op.x(), op.y(), op.senderUserId(), op.fields(), next);
        doc.setServerSeq(next);
        buffer(doc.getDiagramId(), enriched);
        return next;
    }

    public void buffer(String diagramId, WsMessages.OperationMessage op) {
        Deque<BufferedOp> deque = buffers.computeIfAbsent(diagramId,
                k -> new ArrayDeque<>());
        synchronized (deque) {
            deque.addLast(new BufferedOp(op, Instant.now()));
            long cutoffMs = System.currentTimeMillis() - MAX_BUFFER_AGE_MS;
            while (!deque.isEmpty() && (deque.size() > MAX_BUFFER_OPS
                    || deque.peekFirst().at().toEpochMilli() < cutoffMs)) {
                deque.pollFirst();
            }
        }
    }

    /**
     * Ops needed to bring a client at {@code lastSeq} up to date.
     * canReplay=false means the gap fell out of the buffer -> caller must RESYNC.
     */
    public ReplayResult replaySince(String diagramId, long lastSeq) {
        Deque<BufferedOp> deque = buffers.get(diagramId);
        if (deque == null) {
            return new ReplayResult(lastSeq == currentSeqOrZero(diagramId), List.of());
        }
        synchronized (deque) {
            if (deque.isEmpty()) {
                return new ReplayResult(true, List.of());
            }
            long firstSeq = deque.peekFirst().op().serverSeq();
            // Client is behind the retained window (or ahead of the server): cannot replay.
            if (lastSeq + 1 < firstSeq || lastSeq > deque.peekLast().op().serverSeq()) {
                return new ReplayResult(false, List.of());
            }
            List<WsMessages.OperationMessage> ops = new ArrayList<>();
            for (BufferedOp b : deque) {
                if (b.op().serverSeq() > lastSeq) {
                    ops.add(b.op());
                }
            }
            return new ReplayResult(true, ops);
        }
    }

    public long currentSeqOrZero(String diagramId) {
        Deque<BufferedOp> deque = buffers.get(diagramId);
        if (deque == null) {
            return 0L;
        }
        synchronized (deque) {
            return deque.isEmpty() ? 0L : deque.peekLast().op().serverSeq();
        }
    }

    public void clearDiagram(String diagramId) {
        buffers.remove(diagramId);
    }
}
