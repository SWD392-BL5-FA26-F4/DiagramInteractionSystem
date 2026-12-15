package com.dics.websocket;

import com.dics.auth.JwtService;
import com.dics.repository.DiagramRepository;
import com.dics.service.PermissionChecker;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtService jwtService;
    private final DiagramRepository diagramRepository;
    private final PermissionChecker permissionChecker;

    public StompAuthChannelInterceptor(JwtService jwtService,
                                       DiagramRepository diagramRepository,
                                       PermissionChecker permissionChecker) {
        this.jwtService = jwtService;
        this.diagramRepository = diagramRepository;
        this.permissionChecker = permissionChecker;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }
        StompCommand command = accessor.getCommand();

        if (StompCommand.CONNECT.equals(command)) {
            String authHeader = accessor.getFirstNativeHeader("Authorization");
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                throw new IllegalArgumentException("Unauthorized");
            }
            String token = authHeader.substring("Bearer ".length()).trim();
            String userId;
            try {
                userId = jwtService.extractUserId(token);
            } catch (Exception e) {
                throw new IllegalArgumentException("Unauthorized");
            }
            if (userId == null || userId.isBlank()) {
                throw new IllegalArgumentException("Unauthorized");
            }
            accessor.setUser(new UsernamePasswordAuthenticationToken(
                    userId, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            String destination = accessor.getDestination();
            if (destination != null && destination.startsWith("/topic/diagrams/")) {
                if (accessor.getUser() == null) {
                    throw new IllegalArgumentException("Unauthorized");
                }
                String userId = accessor.getUser().getName();
                String diagramId = extractDiagramId(destination);
                if (diagramId == null) {
                    throw new IllegalArgumentException("Forbidden");
                }
                var diagram = diagramRepository.findById(diagramId)
                        .orElseThrow(() -> new IllegalArgumentException("Forbidden"));
                if (!permissionChecker.canView(userId, diagram)) {
                    throw new IllegalArgumentException("Forbidden");
                }
            }
        }
        return message;
    }

    private String extractDiagramId(String destination) {
        // /topic/diagrams/{diagramId}/ops|presence|cursors|system
        String prefix = "/topic/diagrams/";
        if (!destination.startsWith(prefix)) {
            return null;
        }
        String rest = destination.substring(prefix.length());
        int slash = rest.indexOf('/');
        String id = slash >= 0 ? rest.substring(0, slash) : rest;
        return id.isBlank() ? null : id;
    }
}
