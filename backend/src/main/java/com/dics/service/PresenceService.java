package com.dics.service;

import com.dics.dto.CollaborationDtos;
import com.dics.entity.ConnectionStatus;
import com.dics.entity.User;
import com.dics.repository.UserRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Presence (master v1.2 §9.3, BR-34): RAM-first. The display online-list truth
 * is the Yjs Awareness state held by the sidecar; this STOMP surface is a
 * compatibility projection built from the in-RAM membership/connection registry.
 * Display names are resolved ONCE per user at connect time and kept in a RAM
 * name map, so {@link #getPresence} performs zero DB queries (the cursor/presence
 * hot path stays off the DB). DB participant rows remain the audit record of
 * joinedAt/leftAt/role at session events only.
 * Flush/status notifications stay on STOMP; cursor/drag stay ephemeral.
 */
@Service
public class PresenceService {

    private record Conn(String diagramId, String userId, String displayName,
                        String role, ConnectionStatus status) {
    }

    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final MembershipCache membershipCache;
    private final ConcurrentHashMap<String, Conn> connections = new ConcurrentHashMap<>();
    /** userId -> displayName, resolved once at connect/join (never per presence read). */
    private final ConcurrentHashMap<String, String> displayNames = new ConcurrentHashMap<>();

    public PresenceService(UserRepository userRepository,
                           SimpMessagingTemplate messagingTemplate,
                           MembershipCache membershipCache) {
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
        this.membershipCache = membershipCache;
    }

    /** Resolve the display name once and cache it in RAM (single lookup per connect). */
    public String resolveDisplayName(String userId) {
        if (userId == null) {
            return null;
        }
        return displayNames.computeIfAbsent(userId,
                id -> userRepository.findById(id).map(User::getFullName).orElse(null));
    }

    public void trackConnected(String diagramId, String userId, String role) {
        String name = resolveDisplayName(userId);
        connections.put(key(diagramId, userId),
                new Conn(diagramId, userId, name, role, ConnectionStatus.CONNECTED));
    }

    public void trackDisconnected(String diagramId, String userId) {
        connections.computeIfPresent(key(diagramId, userId), (k, v) ->
                new Conn(v.diagramId(), v.userId(), v.displayName(), v.role(), ConnectionStatus.DISCONNECTED));
    }

    public void trackLeft(String diagramId, String userId) {
        connections.remove(key(diagramId, userId));
    }

    /** Evict a cached display name (profile change / account removal). */
    public void evictDisplayName(String userId) {
        if (userId != null) {
            displayNames.remove(userId);
        }
    }

    /** RAM presence list: zero DB queries — names come from the connect-time cache. */
    public List<CollaborationDtos.ParticipantDto> getPresence(String diagramId) {
        List<CollaborationDtos.ParticipantDto> result = new ArrayList<>();
        for (Conn c : connections.values()) {
            if (!c.diagramId().equals(diagramId)) {
                continue;
            }
            result.add(new CollaborationDtos.ParticipantDto(
                    null, null, c.userId(),
                    c.displayName(),
                    c.role(),
                    c.status() != null ? c.status().name() : null,
                    null, null));
        }
        if (result.isEmpty()) {
            // Fallback projection from RAM membership only (names from RAM cache, no DB).
            for (Map.Entry<String, com.dics.entity.EffectiveRole> e : membershipCache.snapshot(diagramId).entrySet()) {
                result.add(new CollaborationDtos.ParticipantDto(
                        null, null, e.getKey(),
                        displayNames.get(e.getKey()),
                        e.getValue().name(), ConnectionStatus.CONNECTED.name(), null, null));
            }
        }
        return result;
    }

    public void broadcastPresence(String diagramId) {
        messagingTemplate.convertAndSend(
                "/topic/diagrams/" + diagramId + "/presence", getPresence(diagramId));
    }

    private String key(String diagramId, String userId) {
        return diagramId + ":" + userId;
    }
}
