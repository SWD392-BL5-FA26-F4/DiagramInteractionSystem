package com.dics.service;

import com.dics.common.ApiException;
import com.dics.dto.AccessDtos;
import com.dics.entity.AccessPermission;
import com.dics.entity.Diagram;
import com.dics.entity.DiagramAccess;
import com.dics.entity.User;
import com.dics.repository.DiagramAccessRepository;
import com.dics.repository.DiagramRepository;
import com.dics.repository.UserRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Access / sharing (M3, DEC-03/04/09).
 * All management operations are owner-only (PermissionChecker.assertOwner).
 * Downgrade (EDITOR-&gt;VIEWER) and revocation force the target out of any live
 * session via CollaborationService.forceLeaveUserFromDiagram (DEC-09) and
 * publish an ACCESS_REVOKED system message on the diagram topic.
 */
@Service
@Transactional
public class AccessService {

    private final DiagramRepository diagramRepository;
    private final DiagramAccessRepository diagramAccessRepository;
    private final UserRepository userRepository;
    private final PermissionChecker permissionChecker;
    private final CollaborationService collaborationService;
    private final SimpMessagingTemplate messagingTemplate;

    public AccessService(DiagramRepository diagramRepository,
                         DiagramAccessRepository diagramAccessRepository,
                         UserRepository userRepository,
                         PermissionChecker permissionChecker,
                         CollaborationService collaborationService,
                         SimpMessagingTemplate messagingTemplate) {
        this.diagramRepository = diagramRepository;
        this.diagramAccessRepository = diagramAccessRepository;
        this.userRepository = userRepository;
        this.permissionChecker = permissionChecker;
        this.collaborationService = collaborationService;
        this.messagingTemplate = messagingTemplate;
    }

    // ---------- list ----------

    @Transactional(readOnly = true)
    public List<AccessDtos.AccessEntryDto> listAccess(String userId, String diagramId) {
        Diagram diagram = loadDiagram(diagramId);
        permissionChecker.assertOwner(userId, diagram);
        return diagramAccessRepository.findByDiagramId(diagramId).stream()
                .map(this::toEntryDto)
                .toList();
    }

    // ---------- grant ----------

    public AccessDtos.AccessEntryDto grantAccess(String userId, String diagramId,
                                                  AccessDtos.GrantAccessRequest req) {
        Diagram diagram = loadDiagram(diagramId);
        permissionChecker.assertOwner(userId, diagram);

        AccessPermission permission = parsePermission(req != null ? req.permission() : null);
        String email = req != null ? req.email() : null;
        User target = userRepository.findByEmail(email)
                .orElseThrow(() -> ApiException.notFound("User not found"));

        if (target.getId().equals(diagram.getOwnerId())) {
            throw ApiException.conflict("Owner already has full access");
        }

        DiagramAccess access = diagramAccessRepository
                .findByDiagramIdAndUserId(diagramId, target.getId())
                .map(existing -> {
                    existing.setPermission(permission);
                    return existing;
                })
                .orElseGet(() -> new DiagramAccess(diagramId, target.getId(), permission));
        access = diagramAccessRepository.save(access);
        // Membership changed: evict RAM entry so the next check re-resolves from DB once.
        permissionChecker.evictMembership(diagramId, target.getId());
        return toEntryDto(access);
    }

    // ---------- change ----------

    public AccessDtos.AccessEntryDto changeAccess(String userId, String diagramId, String accessId,
                                                   AccessDtos.ChangeAccessRequest req) {
        Diagram diagram = loadDiagram(diagramId);
        permissionChecker.assertOwner(userId, diagram);

        AccessPermission newPermission = parsePermission(req != null ? req.permission() : null);
        DiagramAccess access = loadAccess(diagramId, accessId);

        AccessPermission oldPermission = access.getPermission();
        boolean downgrade = oldPermission == AccessPermission.EDITOR
                && newPermission == AccessPermission.VIEWER;

        access.setPermission(newPermission);
        DiagramAccess saved = diagramAccessRepository.save(access);

        permissionChecker.evictMembership(diagramId, access.getUserId());
        if (downgrade) {
            // DEC-09: downgraded user must leave the live session.
            String targetUserId = access.getUserId();
            collaborationService.forceLeaveUserFromDiagram(targetUserId, diagramId);
            messagingTemplate.convertAndSend(
                    "/topic/diagrams/" + diagramId + "/system",
                    Map.of("type", "ACCESS_REVOKED", "userId", targetUserId));
        }
        return toEntryDto(saved);
    }

    // ---------- revoke ----------

    public void revokeAccess(String userId, String diagramId, String accessId) {
        Diagram diagram = loadDiagram(diagramId);
        permissionChecker.assertOwner(userId, diagram);

        DiagramAccess access = loadAccess(diagramId, accessId);
        String targetUserId = access.getUserId();

        diagramAccessRepository.deleteByDiagramIdAndUserId(diagramId, targetUserId);
        // Flush so the row is gone in this transaction before force-leave checks participation.
        diagramAccessRepository.flush();
        permissionChecker.evictMembership(diagramId, targetUserId);

        // DEC-09: revoked user must leave the live session.
        collaborationService.forceLeaveUserFromDiagram(targetUserId, diagramId);
        messagingTemplate.convertAndSend(
                "/topic/diagrams/" + diagramId + "/system",
                Map.of("type", "ACCESS_REVOKED", "userId", targetUserId));
    }

    // ---------- share link ----------

    public AccessDtos.ShareLinkDto createShareLink(String userId, String diagramId,
                                                    String permission, Integer expiresInHours) {
        Diagram diagram = loadDiagram(diagramId);
        permissionChecker.assertOwner(userId, diagram);

        AccessPermission perm = parsePermission(permission);
        String token = UUID.randomUUID().toString();
        long hours = expiresInHours != null ? expiresInHours.longValue() : 168L;
        Instant expiresAt = Instant.now().plus(Duration.ofHours(hours));

        diagram.setShareToken(token);
        diagram.setSharePermission(perm);
        diagram.setShareExpiresAt(expiresAt);
        diagram.touch();
        diagramRepository.save(diagram);

        return new AccessDtos.ShareLinkDto(token, perm.name(), expiresAt, "/share/" + token);
    }

    public void revokeShareLink(String userId, String diagramId) {
        Diagram diagram = loadDiagram(diagramId);
        permissionChecker.assertOwner(userId, diagram);

        diagram.setShareToken(null);
        diagram.setSharePermission(null);
        diagram.setShareExpiresAt(null);
        diagram.touch();
        diagramRepository.save(diagram);
    }

    // ---------- redeem (DEC-04) ----------

    public AccessDtos.RedeemResponse redeemShareLink(String userId, String token) {
        permissionChecker.assertAuthenticated(userId);
        if (token == null || token.isBlank()) {
            throw ApiException.badRequest("Share token is required");
        }
        Diagram diagram = diagramRepository.findByShareToken(token)
                .orElseThrow(() -> ApiException.notFound("Share link not found or revoked"));

        if (diagram.getShareExpiresAt() != null && diagram.getShareExpiresAt().isBefore(Instant.now())) {
            throw ApiException.forbidden("Share link expired");
        }

        // Owner redeeming own link: idempotent, no DiagramAccess row needed.
        if (userId.equals(diagram.getOwnerId())) {
            return new AccessDtos.RedeemResponse(diagram.getId(), null, "OWNER");
        }

        // Existing access: return as-is, never downgrade (may be EDITOR > link VIEWER).
        var existing = diagramAccessRepository.findByDiagramIdAndUserId(diagram.getId(), userId);
        if (existing.isPresent()) {
            String perm = existing.get().getPermission() != null
                    ? existing.get().getPermission().name() : null;
            return new AccessDtos.RedeemResponse(diagram.getId(), perm, perm);
        }

        AccessPermission perm = diagram.getSharePermission() != null
                ? diagram.getSharePermission() : AccessPermission.VIEWER;
        DiagramAccess access = new DiagramAccess(diagram.getId(), userId, perm);
        diagramAccessRepository.save(access);
        permissionChecker.evictMembership(diagram.getId(), userId);
        return new AccessDtos.RedeemResponse(diagram.getId(), perm.name(), perm.name());
    }

    // ---------- helpers ----------

    private Diagram loadDiagram(String diagramId) {
        return diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found"));
    }

    private DiagramAccess loadAccess(String diagramId, String accessId) {
        DiagramAccess access = diagramAccessRepository.findById(accessId)
                .orElseThrow(() -> ApiException.notFound("Access not found"));
        if (!diagramId.equals(access.getDiagramId())) {
            throw ApiException.notFound("Access not found");
        }
        return access;
    }

    private AccessDtos.AccessEntryDto toEntryDto(DiagramAccess access) {
        String fullName = "";
        String email = "";
        if (access.getUserId() != null) {
            var user = userRepository.findById(access.getUserId());
            if (user.isPresent()) {
                fullName = user.get().getFullName() != null ? user.get().getFullName() : "";
                email = user.get().getEmail() != null ? user.get().getEmail() : "";
            }
        }
        return new AccessDtos.AccessEntryDto(
                access.getId(),
                access.getDiagramId(),
                access.getUserId(),
                fullName,
                email,
                access.getPermission() != null ? access.getPermission().name() : null,
                access.getGrantedAt());
    }

    private AccessPermission parsePermission(String raw) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.badRequest("Permission is required");
        }
        String normalized = raw.trim().toUpperCase();
        if ("OWNER".equals(normalized)) {
            throw ApiException.badRequest("OWNER is not a grantable permission");
        }
        try {
            return AccessPermission.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("Invalid permission: " + raw + ". Allowed: VIEWER, EDITOR");
        }
    }
}
