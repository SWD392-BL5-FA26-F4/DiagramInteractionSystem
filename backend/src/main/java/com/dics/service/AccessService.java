package com.dics.service;

import com.dics.common.ApiException;
import com.dics.dto.AccessDtos;
import com.dics.entity.AccessPermission;
import com.dics.entity.Diagram;
import com.dics.entity.DiagramAccess;
import com.dics.entity.DiagramInvitation;
import com.dics.entity.InvitationStatus;
import com.dics.entity.User;
import com.dics.repository.DiagramAccessRepository;
import com.dics.repository.DiagramInvitationRepository;
import com.dics.repository.DiagramRepository;
import com.dics.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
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

    private static final Logger log = LoggerFactory.getLogger(AccessService.class);

    private final DiagramRepository diagramRepository;
    private final DiagramAccessRepository diagramAccessRepository;
    private final DiagramInvitationRepository diagramInvitationRepository;
    private final UserRepository userRepository;
    private final PermissionChecker permissionChecker;
    private final CollaborationService collaborationService;
    private final SimpMessagingTemplate messagingTemplate;
    private final EmailNotificationService emailService;
    private final String frontendUrl;

    public AccessService(DiagramRepository diagramRepository,
                         DiagramAccessRepository diagramAccessRepository,
                         DiagramInvitationRepository diagramInvitationRepository,
                         UserRepository userRepository,
                         PermissionChecker permissionChecker,
                         CollaborationService collaborationService,
                         SimpMessagingTemplate messagingTemplate,
                         EmailNotificationService emailService,
                         @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.diagramRepository = diagramRepository;
        this.diagramAccessRepository = diagramAccessRepository;
        this.diagramInvitationRepository = diagramInvitationRepository;
        this.userRepository = userRepository;
        this.permissionChecker = permissionChecker;
        this.collaborationService = collaborationService;
        this.messagingTemplate = messagingTemplate;
        this.emailService = emailService;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    // ---------- list ----------

    @Transactional(readOnly = true)
    public List<AccessDtos.AccessEntryDto> listAccess(String userId, String diagramId) {
        Diagram diagram = loadDiagram(diagramId);
        permissionChecker.assertOwner(userId, diagram);
        List<AccessDtos.AccessEntryDto> entries = new ArrayList<>(diagramAccessRepository.findByDiagramId(diagramId)
                .stream().map(this::toEntryDto).toList());
        entries.addAll(diagramInvitationRepository
                .findByDiagramIdAndStatus(diagramId, InvitationStatus.PENDING)
                .stream().map(this::toInvitationDto).toList());
        return entries;
    }

    // ---------- grant ----------

    public AccessDtos.AccessEntryDto grantAccess(String userId, String diagramId,
                                                  AccessDtos.GrantAccessRequest req) {
        Diagram diagram = loadDiagram(diagramId);
        permissionChecker.assertOwner(userId, diagram);

        AccessPermission permission = parsePermission(req != null ? req.permission() : null);
        String email = req != null && req.email() != null ? req.email().trim().toLowerCase() : null;
        if (email == null || email.isBlank()) {
            throw ApiException.badRequest("Email is required");
        }
        String inviterName = userRepository.findById(userId).map(User::getFullName).orElse("");
        var target = userRepository.findByEmail(email);
        if (target.isEmpty()) {
            DiagramInvitation invitation = diagramInvitationRepository
                    .findByDiagramIdAndEmail(diagramId, email)
                    .orElseGet(() -> new DiagramInvitation(
                            diagramId, email, permission, userId, Instant.now().plus(Duration.ofDays(7))));
            invitation.prepareInvite(permission, userId, Instant.now().plus(Duration.ofDays(7)));
            invitation = diagramInvitationRepository.save(invitation);
            try {
                emailService.sendDiagramInvitation(email, diagram.getName(), permission.name(),
                        frontendUrl + "/invite/" + invitation.getToken(), inviterName);
            } catch (RuntimeException ex) {
                log.warn("Could not send diagram invitation email for diagram {}", diagramId);
            }
            return toInvitationDto(invitation);
        }

        User invitedUser = target.get();
        if (invitedUser.getId().equals(diagram.getOwnerId())) {
            throw ApiException.conflict("Owner already has full access");
        }

        DiagramAccess access = diagramAccessRepository
                .findByDiagramIdAndUserId(diagramId, invitedUser.getId())
                .map(existing -> {
                    existing.setPermission(permission);
                    return existing;
                })
                .orElseGet(() -> new DiagramAccess(diagramId, invitedUser.getId(), permission));
        access = diagramAccessRepository.save(access);
        diagramInvitationRepository.findByDiagramIdAndEmail(diagramId, email).ifPresent(invitation -> {
            invitation.setStatus(InvitationStatus.ACCEPTED);
            invitation.setAcceptedAt(Instant.now());
            diagramInvitationRepository.save(invitation);
        });
        // Membership changed: evict RAM entry so the next check re-resolves from DB once.
        permissionChecker.evictMembership(diagramId, invitedUser.getId());
        try {
            emailService.sendDiagramShared(invitedUser.getEmail(), diagram.getName(), permission.name(),
                    frontendUrl + "/diagrams/" + diagramId, inviterName);
        } catch (RuntimeException ex) {
            log.warn("Could not send diagram share email for diagram {}", diagramId);
        }
        return toEntryDto(access);
    }

    // ---------- change ----------

    public AccessDtos.AccessEntryDto changeAccess(String userId, String diagramId, String accessId,
                                                   AccessDtos.ChangeAccessRequest req) {
        Diagram diagram = loadDiagram(diagramId);
        permissionChecker.assertOwner(userId, diagram);

        AccessPermission newPermission = parsePermission(req != null ? req.permission() : null);
        DiagramInvitation invitation = diagramInvitationRepository.findById(accessId)
                .filter(inv -> diagramId.equals(inv.getDiagramId()))
                .orElse(null);
        if (invitation != null) {
            invitation.setPermission(newPermission);
            return toInvitationDto(diagramInvitationRepository.save(invitation));
        }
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

        DiagramInvitation invitation = diagramInvitationRepository.findById(accessId)
                .filter(inv -> diagramId.equals(inv.getDiagramId()))
                .orElse(null);
        if (invitation != null) {
            invitation.setStatus(InvitationStatus.REVOKED);
            diagramInvitationRepository.save(invitation);
            return;
        }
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

        markMatchingInvitationAccepted(diagram.getId(), userId);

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

    public AccessDtos.RedeemResponse redeemInvitation(String userId, String token) {
        permissionChecker.assertAuthenticated(userId);
        if (token == null || token.isBlank()) {
            throw ApiException.badRequest("Invitation token is required");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.unauthorized("Authenticated user not found"));
        DiagramInvitation invitation = diagramInvitationRepository.findByToken(token)
                .orElseThrow(() -> ApiException.notFound("Invitation not found"));
        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw ApiException.badRequest("Invitation is no longer active");
        }
        if (invitation.getExpiresAt().isBefore(Instant.now())) {
            throw ApiException.forbidden("Invitation has expired");
        }
        if (user.getEmail() == null || !invitation.getEmail().equalsIgnoreCase(user.getEmail())) {
            throw ApiException.forbidden("This invitation belongs to another email address");
        }

        Diagram diagram = loadDiagram(invitation.getDiagramId());
        if (userId.equals(diagram.getOwnerId())) {
            invitation.setStatus(InvitationStatus.ACCEPTED);
            invitation.setAcceptedAt(Instant.now());
            diagramInvitationRepository.save(invitation);
            return new AccessDtos.RedeemResponse(diagram.getId(), null, "OWNER");
        }

        AccessPermission permission = invitation.getPermission();
        DiagramAccess access = diagramAccessRepository.findByDiagramIdAndUserId(diagram.getId(), userId)
                .map(existing -> {
                    if (existing.getPermission() != AccessPermission.EDITOR) {
                        existing.setPermission(permission);
                    }
                    return existing;
                })
                .orElseGet(() -> new DiagramAccess(diagram.getId(), userId, permission));
        access = diagramAccessRepository.save(access);
        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitation.setAcceptedAt(Instant.now());
        diagramInvitationRepository.save(invitation);
        permissionChecker.evictMembership(diagram.getId(), userId);
        String role = access.getPermission() != null ? access.getPermission().name() : permission.name();
        return new AccessDtos.RedeemResponse(diagram.getId(), role, role);
    }

    // ---------- helpers ----------

    private Diagram loadDiagram(String diagramId) {
        return diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found"));
    }

    private void markMatchingInvitationAccepted(String diagramId, String userId) {
        userRepository.findById(userId).map(User::getEmail).ifPresent(email ->
                diagramInvitationRepository.findByDiagramIdAndEmail(diagramId, email)
                        .filter(inv -> inv.getStatus() == InvitationStatus.PENDING)
                        .ifPresent(inv -> {
                            inv.setStatus(InvitationStatus.ACCEPTED);
                            inv.setAcceptedAt(Instant.now());
                            diagramInvitationRepository.save(inv);
                        }));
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
                access.getGrantedAt(),
                "ACTIVE");
    }

    private AccessDtos.AccessEntryDto toInvitationDto(DiagramInvitation invitation) {
        return new AccessDtos.AccessEntryDto(
                invitation.getId(),
                invitation.getDiagramId(),
                null,
                "",
                invitation.getEmail(),
                invitation.getPermission() != null ? invitation.getPermission().name() : null,
                invitation.getCreatedAt(),
                invitation.getStatus().name());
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
