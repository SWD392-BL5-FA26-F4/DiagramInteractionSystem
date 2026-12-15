package com.dics.websocket;

import com.dics.common.ApiException;
import com.dics.service.CollaborationService;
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
import java.util.Map;

@Controller
public class CollaborationWsController {

    private final CollaborationService collaborationService;
    private final SynchronizationService synchronizationService;
    private final PresenceService presenceService;
    private final SimpMessagingTemplate messagingTemplate;

    public CollaborationWsController(CollaborationService collaborationService,
                                     SynchronizationService synchronizationService,
                                     PresenceService presenceService,
                                     SimpMessagingTemplate messagingTemplate) {
        this.collaborationService = collaborationService;
        this.synchronizationService = synchronizationService;
        this.presenceService = presenceService;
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
            collaborationService.joinSession(userId, diagramId);
            collaborationService.markConnected(userId, diagramId);
            presenceService.broadcastPresence(diagramId);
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
        String userId = requireUserId(principal);
        // Only broadcast for active participants (view permission already re-checked on SUBSCRIBE;
        // REST/WS join gates membership). Silently ignore non-participants.
        boolean isParticipant = collaborationService.getActiveSession(diagramId).isPresent()
                && collaborationService.listActiveParticipants(diagramId).stream()
                        .anyMatch(p -> userId.equals(p.getUserId()));
        if (!isParticipant) {
            return;
        }
        String clientId = cursor != null ? cursor.clientId() : null;
        Double x = cursor != null ? cursor.x() : null;
        Double y = cursor != null ? cursor.y() : null;
        messagingTemplate.convertAndSend("/topic/diagrams/" + diagramId + "/cursors",
                Map.of("userId", userId, "x", x != null ? x : 0, "y", y != null ? y : 0,
                        "clientId", clientId != null ? clientId : ""));
    }

    @MessageMapping("/diagrams/{diagramId}/leave")
    public void leave(@DestinationVariable String diagramId,
                      @Payload(required = false) WsMessages.LeaveRequest req,
                      Principal principal) {
        String userId = principal == null ? null : principal.getName();
        if (userId == null || userId.isBlank()) {
            return;
        }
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
