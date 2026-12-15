package com.dics.service;

import com.dics.common.ApiException;
import com.dics.entity.Diagram;
import com.dics.repository.DiagramRepository;
import com.dics.websocket.WsMessages;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Real-time operation synchronization (ADR-01).
 * Server orders operations with a per-diagram monotonic sequence; clients
 * apply in serverSeq order. Conflict policy is last-writer-wins per object
 * id (operations are applied sequentially by the server to Diagram.content).
 * Every operation re-checks edit permission server-side (BR-08/19: Viewer
 * rejected). Persistence is Diagram.content only — never a DiagramVersion
 * (BR-17 AutoSave semantics; versions are explicit snapshots).
 */
@Service
@Transactional
public class SynchronizationService {

    private final DiagramRepository diagramRepository;
    private final PermissionChecker permissionChecker;
    private final SimpMessagingTemplate messagingTemplate;
    private final ConcurrentHashMap<String, AtomicLong> sequences = new ConcurrentHashMap<>();

    public SynchronizationService(DiagramRepository diagramRepository,
                                  PermissionChecker permissionChecker,
                                  SimpMessagingTemplate messagingTemplate) {
        this.diagramRepository = diagramRepository;
        this.permissionChecker = permissionChecker;
        this.messagingTemplate = messagingTemplate;
    }

    public WsMessages.OperationMessage applyAndBroadcast(String userId, String diagramId,
                                                          WsMessages.OperationMessage op) {
        if (op == null || op.type() == null || op.type().isBlank()) {
            throw ApiException.badRequest("Operation type is required");
        }
        Diagram diagram = diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found: " + diagramId));
        permissionChecker.assertCanEdit(userId, diagram);

        String content = diagram.getContent();
        String newContent;
        switch (op.type().trim().toUpperCase()) {
            case "UPSERT_OBJECT" -> {
                if (op.object() == null) {
                    throw ApiException.badRequest("UPSERT_OBJECT requires object");
                }
                newContent = DiagramContentHelper.applyUpsert(content, op.object());
            }
            case "DELETE_OBJECT" -> {
                if (op.objectId() == null || op.objectId().isBlank()) {
                    throw ApiException.badRequest("DELETE_OBJECT requires objectId");
                }
                newContent = DiagramContentHelper.applyDelete(content, op.objectId());
            }
            case "MOVE_OBJECT" -> {
                String objectId = op.objectId();
                if ((objectId == null || objectId.isBlank()) && op.object() != null
                        && op.object().hasNonNull("id")) {
                    objectId = op.object().get("id").asText();
                }
                if (objectId == null || objectId.isBlank()) {
                    throw ApiException.badRequest("MOVE_OBJECT requires objectId");
                }
                double x;
                double y;
                if (op.object() != null && op.object().hasNonNull("x") && op.object().hasNonNull("y")) {
                    x = op.object().get("x").asDouble();
                    y = op.object().get("y").asDouble();
                } else if (op.x() != null && op.y() != null) {
                    x = op.x();
                    y = op.y();
                } else {
                    throw ApiException.badRequest("MOVE_OBJECT requires x/y");
                }
                newContent = DiagramContentHelper.applyMove(content, objectId, x, y);
            }
            default -> throw ApiException.badRequest("Unknown operation type: " + op.type());
        }

        diagram.setContent(newContent);
        diagram.touch();
        diagramRepository.save(diagram);

        long seq = sequences.computeIfAbsent(diagramId, k -> new AtomicLong(0))
                .incrementAndGet();
        WsMessages.OperationMessage enriched = new WsMessages.OperationMessage(
                op.opId(), op.clientId(), op.type(), op.objectId(), op.object(),
                op.x(), op.y(), userId, seq);
        messagingTemplate.convertAndSend("/topic/diagrams/" + diagramId + "/ops", enriched);
        return enriched;
    }

    public String recoverState(String userId, String diagramId) {
        Diagram diagram = diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found: " + diagramId));
        permissionChecker.assertCanView(userId, diagram);
        return diagram.getContent();
    }
}
