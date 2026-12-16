package com.dics.service;

import com.dics.common.ApiException;
import com.dics.entity.Diagram;
import com.dics.repository.DiagramRepository;
import com.dics.websocket.WsMessages;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Real-time operation synchronization (master v1.2 §12.2 canonical chain).
 * Per-diagram lock -> authorization (RAM membership cache first) -> apply to
 * RAM LiveDocument -> assign serverSeq (exactly +1 per accepted transaction)
 * -> ring-buffer -> broadcast BEFORE lock release. No DB write per op:
 * {@link FlushScheduler} is the single debounced writer of Diagram.content.
 * Rejected ops get no seq, are never broadcast, and never burn a sequence number.
 * Field-minimized ops: MOVE={x,y}, PATCH=changed fields, CREATE/UPSERT whole object.
 */
@Service
public class SynchronizationService {

    private final DiagramRepository diagramRepository;
    private final PermissionChecker permissionChecker;
    private final SimpMessagingTemplate messagingTemplate;
    private final LiveDocumentStore liveDocumentStore;
    private final SequenceService sequenceService;
    private final FlushScheduler flushScheduler;
    private final MetricsService metricsService;

    public SynchronizationService(DiagramRepository diagramRepository,
                                  PermissionChecker permissionChecker,
                                  SimpMessagingTemplate messagingTemplate,
                                  LiveDocumentStore liveDocumentStore,
                                  SequenceService sequenceService,
                                  FlushScheduler flushScheduler,
                                  MetricsService metricsService) {
        this.diagramRepository = diagramRepository;
        this.permissionChecker = permissionChecker;
        this.messagingTemplate = messagingTemplate;
        this.liveDocumentStore = liveDocumentStore;
        this.sequenceService = sequenceService;
        this.flushScheduler = flushScheduler;
        this.metricsService = metricsService;
    }

    public WsMessages.OperationMessage applyAndBroadcast(String userId, String diagramId,
                                                          WsMessages.OperationMessage op) {
        if (op == null || op.type() == null || op.type().isBlank()) {
            throw ApiException.badRequest("Operation type is required");
        }
        long startedNanos = System.nanoTime();
        return liveDocumentStore.withLock(diagramId, () -> {
            Diagram diagram = diagramRepository.findById(diagramId)
                    .orElseThrow(() -> ApiException.notFound("Diagram not found: " + diagramId));
            permissionChecker.assertCanEdit(userId, diagram);

            LiveDocument doc = liveDocumentStore.loadOrCreate(diagramId);
            String newContent = applyToRam(doc.getContentJson(), op);

            WsMessages.OperationMessage stamped = new WsMessages.OperationMessage(
                    op.opId(), op.clientId(), op.type(), op.objectId(), op.object(),
                    op.x(), op.y(), userId, op.fields(), null);
            long seq = sequenceService.assignNext(doc, stamped);
            WsMessages.OperationMessage enriched = new WsMessages.OperationMessage(
                    stamped.opId(), stamped.clientId(), stamped.type(), stamped.objectId(),
                    stamped.object(), stamped.x(), stamped.y(), userId, stamped.fields(), seq);

            doc.applyAccepted(newContent, seq, userId);
            flushScheduler.scheduleFlush(diagramId);

            // RAM commit point reached: broadcast before releasing the diagram lock.
            messagingTemplate.convertAndSend("/topic/diagrams/" + diagramId + "/ops", enriched);
            long latencyMs = (System.nanoTime() - startedNanos) / 1_000_000L;
            metricsService.recordBroadcast(latencyMs);
            metricsService.setFlushLag(diagramId, doc.getServerSeq() - doc.getLastFlushedSeq());
            return enriched;
        });
    }

    private String applyToRam(String content, WsMessages.OperationMessage op) {
        return switch (op.type().trim().toUpperCase()) {
            case "UPSERT_OBJECT", "CREATE_OBJECT" -> {
                if (op.object() == null) {
                    throw ApiException.badRequest("UPSERT_OBJECT requires object");
                }
                yield DiagramContentHelper.applyUpsert(content, op.object());
            }
            case "DELETE_OBJECT" -> {
                if (op.objectId() == null || op.objectId().isBlank()) {
                    throw ApiException.badRequest("DELETE_OBJECT requires objectId");
                }
                yield DiagramContentHelper.applyDelete(content, op.objectId());
            }
            case "MOVE_OBJECT" -> {
                String objectId = resolveObjectId(op);
                double x;
                double y;
                if (op.fields() != null && op.fields().hasNonNull("x") && op.fields().hasNonNull("y")) {
                    x = op.fields().get("x").asDouble();
                    y = op.fields().get("y").asDouble();
                } else if (op.object() != null && op.object().hasNonNull("x") && op.object().hasNonNull("y")) {
                    x = op.object().get("x").asDouble();
                    y = op.object().get("y").asDouble();
                } else if (op.x() != null && op.y() != null) {
                    x = op.x();
                    y = op.y();
                } else {
                    throw ApiException.badRequest("MOVE_OBJECT requires x/y");
                }
                yield DiagramContentHelper.applyMove(content, objectId, x, y);
            }
            case "PATCH_OBJECT" -> {
                String objectId = resolveObjectId(op);
                if (op.fields() == null) {
                    throw ApiException.badRequest("PATCH_OBJECT requires fields");
                }
                yield DiagramContentHelper.applyPatch(content, objectId, op.fields());
            }
            default -> throw ApiException.badRequest("Unknown operation type: " + op.type());
        };
    }

    private String resolveObjectId(WsMessages.OperationMessage op) {
        String objectId = op.objectId();
        if ((objectId == null || objectId.isBlank()) && op.object() != null
                && op.object().hasNonNull("id")) {
            objectId = op.object().get("id").asText();
        }
        if (objectId == null || objectId.isBlank()) {
            throw ApiException.badRequest("Operation requires objectId");
        }
        return objectId;
    }

    /**
     * JOIN/REQUEST_REPLAY resolution: REPLAY buffered ops if the ring-buffer
     * covers the gap and the document is resident, else full-state resync.
     */
    public ReplayOutcome resolveReplay(String diagramId, long lastSeq) {
        return liveDocumentStore.withLock(diagramId, () -> {
            boolean live = liveDocumentStore.peek(diagramId).isPresent();
            SequenceService.ReplayResult replay = sequenceService.replaySince(diagramId, lastSeq);
            if (!live || !replay.canReplay()) {
                LiveDocument doc = liveDocumentStore.loadOrCreate(diagramId);
                metricsService.incResync();
                return new ReplayOutcome(false, List.of(), doc.getContentJson(), doc.getServerSeq());
            }
            metricsService.incReplay();
            return new ReplayOutcome(true, replay.ops(), null, sequenceService.currentSeqOrZero(diagramId));
        });
    }

    public record ReplayOutcome(boolean replayed, List<WsMessages.OperationMessage> ops,
                                String fullContent, long serverSeq) {
    }

    /** State recovery: RAM LiveDocument when live (cold-load overlay applied), else DB content. */
    public String recoverState(String userId, String diagramId) {
        Diagram diagram = diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found: " + diagramId));
        permissionChecker.assertCanView(userId, diagram);
        return liveDocumentStore.withLock(diagramId,
                () -> liveDocumentStore.loadOrCreate(diagramId).getContentJson());
    }

    public long currentSeq(String userId, String diagramId) {
        Diagram diagram = diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found: " + diagramId));
        permissionChecker.assertCanView(userId, diagram);
        return liveDocumentStore.withLock(diagramId,
                () -> liveDocumentStore.loadOrCreate(diagramId).getServerSeq());
    }
}
