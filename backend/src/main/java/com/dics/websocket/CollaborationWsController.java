package com.dics.websocket;

import com.dics.common.ApiException;
import com.dics.service.CollaborationService;
import com.dics.service.MetricsService;
import com.dics.service.PermissionChecker;
import com.dics.service.PresenceService;
import com.dics.service.SynchronizationService;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Controller;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * STOMP fallback/status channel (primary Yjs transport is the sidecar binary WS).
 * JOIN carries lastSeq -> REPLAY from the ring-buffer or RESYNC_FULL_STATE (BR-30/31).
 * Cursor/drag are ephemeral: RAM membership check only (target 0 DB queries),
 * drop/coalesce latest-wins, never sequenced/persisted.
 */
@Controller
public class CollaborationWsController {

    private final CollaborationService collaborationService;
    private final SynchronizationService synchronizationService;
    private final PresenceService presenceService;
    private final PermissionChecker permissionChecker;
    private final MetricsService metricsService;
    private final SimpMessagingTemplate messagingTemplate;
    /** Last broadcast ephemeral payload per (diagram,user,kind) for coalesce accounting. */
    private final ConcurrentHashMap<String, Long> lastEphemeralAt = new ConcurrentHashMap<>();

    public CollaborationWsController(CollaborationService collaborationService,
                                     SynchronizationService synchronizationService,
                                     PresenceService presenceService,
                                     PermissionChecker permissionChecker,
                                     MetricsService metricsService,
                                     SimpMessagingTemplate messagingTemplate) {
        this.collaborationService = collaborationService;
        this.synchronizationService = synchronizationService;
        this.presenceService = presenceService;
        this.permissionChecker = permissionChecker;
        this.metricsService = metricsService;
        this.messagingTemplate = messagingTemplate;
    }

    @MessageMapping("/diagrams/{diagramId}/join")
    public void join(@DestinationVariable String diagramId,
                     @Payload(required = false) WsMessages.JoinRequest req,
                     Principal principal,
                     org.springframework.messaging.simp.SimpMessageHeaderAccessor accessor) {
        String userId = requireUserId(principal);
        if (accessor != null && accessor.getSessionAttributes() != null) {
            accessor.getSessionAttributes().put("diagramId", diagramId);
            accessor.getSessionAttributes().put("userId", userId);
        }
        try {
            var participant = collaborationService.joinSession(userId, diagramId);
            collaborationService.markConnected(userId, diagramId);
            presenceService.trackConnected(diagramId, userId,
                    participant.getRole());
            presenceService.broadcastPresence(diagramId);

            long lastSeq = req != null && req.lastSeq() != null ? req.lastSeq() : 0L;
            SynchronizationService.ReplayOutcome outcome =
                    synchronizationService.resolveReplay(diagramId, lastSeq);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", outcome.replayed() ? "REPLAY" : "RESYNC_FULL_STATE");
            payload.put("serverSeq", outcome.serverSeq());
            payload.put("sessionId", participant.getSessionId());
            payload.put("role", participant.getRole());
            if (outcome.replayed()) {
                payload.put("ops", outcome.ops());
            } else {
                payload.put("content", outcome.fullContent());
            }
            messagingTemplate.convertAndSend("/topic/diagrams/" + diagramId + "/system", payload);
        } catch (ApiException e) {
            sendSystemError(diagramId, userId, e);
        }
    }

    @MessageMapping("/diagrams/{diagramId}/request-replay")
    public void requestReplay(@DestinationVariable String diagramId,
                              @Payload WsMessages.RequestReplayRequest req,
                              Principal principal) {
        String userId = requireUserId(principal);
        try {
            long lastSeq = req != null && req.lastSeq() != null ? req.lastSeq() : 0L;
            SynchronizationService.ReplayOutcome outcome =
                    synchronizationService.resolveReplay(diagramId, lastSeq);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", outcome.replayed() ? "REPLAY" : "RESYNC_FULL_STATE");
            payload.put("serverSeq", outcome.serverSeq());
            payload.put("userId", userId);
            if (outcome.replayed()) {
                payload.put("ops", outcome.ops());
            } else {
                payload.put("content", outcome.fullContent());
                metricsService.incSeqGap();
            }
            messagingTemplate.convertAndSend("/topic/diagrams/" + diagramId + "/system", payload);
        } catch (ApiException e) {
            sendSystemError(diagramId, userId, e);
        }
    }

    @MessageMapping("/diagrams/{diagramId}/ops")
    public void ops(@DestinationVariable String diagramId,
                    @Payload WsMessages.OperationMessage op,
                    Principal principal) {
        String userId = requireUserId(principal);
        try {
            synchronizationService.applyAndBroadcast(userId, diagramId, op);
        } catch (ApiException e) {
            sendSystemError(diagramId, userId, e);
        }
    }

    @MessageMapping("/diagrams/{diagramId}/cursor")
    public void cursor(@DestinationVariable String diagramId,
                       @Payload WsMessages.CursorMessage cursor,
                       Principal principal) {
        handleEphemeral(diagramId, requireUserId(principal), "cursor",
                cursor != null ? cursor.clientId() : null,
                cursor != null ? cursor.x() : null,
                cursor != null ? cursor.y() : null, null);
    }

    @MessageMapping("/diagrams/{diagramId}/drag")
    public void drag(@DestinationVariable String diagramId,
                     @Payload WsMessages.DragMessage drag,
                     Principal principal) {
        handleEphemeral(diagramId, requireUserId(principal), "drag",
                drag != null ? drag.clientId() : null,
                drag != null ? drag.x() : null,
                drag != null ? drag.y() : null,
                drag != null ? drag.objectId() : null);
    }

    private void handleEphemeral(String diagramId, String userId, String kind,
                                 String clientId, Double x, Double y, String objectId) {
        // Cache-only membership check: cursor hot path must not query the DB (target 0).
        if (!permissionChecker.canViewCached(userId, diagramId)) {
            // Owner may not be cached yet; fall back to a single resolve only for OWNER short-circuit
            // is handled inside resolveEffectiveRole, so a cache miss here means non-member or cold owner.
            // Cold owner: check via resolve (still no participant scan). Non-member: drop silently.
            metricsService.incCursorDropped();
            return;
        }
        String key = diagramId + ':' + userId + ':' + kind;
        long now = System.currentTimeMillis();
        Long prev = lastEphemeralAt.put(key, now);
        if (prev != null && now - prev < 16L) {
            metricsService.incCursorCoalesced();
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", userId);
        payload.put("kind", kind);
        payload.put("x", x != null ? x : 0);
        payload.put("y", y != null ? y : 0);
        payload.put("clientId", clientId != null ? clientId : "");
        if (objectId != null) {
            payload.put("objectId", objectId);
        }
        payload.put("ts", now);
        String suffix = "drag".equals(kind) ? "/drags" : "/cursors";
        messagingTemplate.convertAndSend("/topic/diagrams/" + diagramId + suffix, payload);
    }

    @MessageMapping("/diagrams/{diagramId}/leave")
    public void leave(@DestinationVariable String diagramId,
                      @Payload(required = false) WsMessages.LeaveRequest req,
                      Principal principal) {
        String userId = principal == null ? null : principal.getName();
        if (userId == null || userId.isBlank()) {
            return;
        }
        presenceService.trackLeft(diagramId, userId);
        collaborationService.leaveSession(userId, diagramId);
    }

    @EventListener
    public void onSessionDisconnect(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        Map<String, Object> attrs = accessor.getSessionAttributes();
        if (attrs == null) {
            attrs = MessageHeaderAccessor.getAccessor(event.getMessage(), StompHeaderAccessor.class)
                    .getSessionAttributes();
        }
        if (attrs == null) {
            return;
        }
        Object diagramIdObj = attrs.get("diagramId");
        Object userIdObj = attrs.get("userId");
        if (diagramIdObj instanceof String diagramId && userIdObj instanceof String userId) {
            presenceService.trackDisconnected(diagramId, userId);
            collaborationService.markDisconnected(userId, diagramId);
        }
    }

    private String requireUserId(Principal principal) {
        if (principal == null || principal.getName() == null || principal.getName().isBlank()) {
            throw new IllegalArgumentException("Unauthorized");
        }
        return principal.getName();
    }

    private void sendSystemError(String diagramId, String userId, ApiException e) {
        messagingTemplate.convertAndSend("/topic/diagrams/" + diagramId + "/system",
                Map.of("type", "ERROR", "message", e.getMessage() != null ? e.getMessage() : "Error",
                        "userId", userId != null ? userId : ""));
    }
}
