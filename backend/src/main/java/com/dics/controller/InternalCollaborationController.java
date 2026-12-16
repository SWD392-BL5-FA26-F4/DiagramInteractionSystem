package com.dics.controller;

import com.dics.common.ApiException;
import com.dics.common.ApiResponse;
import com.dics.entity.Diagram;
import com.dics.entity.EffectiveRole;
import com.dics.repository.DiagramRepository;
import com.dics.service.FlushScheduler;
import com.dics.service.LiveDocument;
import com.dics.service.LiveDocumentStore;
import com.dics.service.PermissionChecker;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;

/**
 * Internal callback API for the Node Yjs sidecar (master §12.1, ADR-07 PROPOSAL).
 * Authenticated by the shared secret header {@code X-Internal-Secret} (never a
 * user JWT). Endpoints: authz-check (role before apply), cold-load (content +
 * authoritative serverSeq), persist-state (FlushScheduler single-writer sink).
 * Sidecar contract: see {@code collab-sidecar/README.md}.
 */
@RestController
@RequestMapping("/internal/collab")
public class InternalCollaborationController {

    private final String internalSecret;
    private final PermissionChecker permissionChecker;
    private final DiagramRepository diagramRepository;
    private final LiveDocumentStore liveDocumentStore;
    private final FlushScheduler flushScheduler;

    public InternalCollaborationController(
            @Value("${app.internal.secret:dev-internal-secret-change-me}") String internalSecret,
            PermissionChecker permissionChecker,
            DiagramRepository diagramRepository,
            LiveDocumentStore liveDocumentStore,
            FlushScheduler flushScheduler) {
        this.internalSecret = internalSecret;
        this.permissionChecker = permissionChecker;
        this.diagramRepository = diagramRepository;
        this.liveDocumentStore = liveDocumentStore;
        this.flushScheduler = flushScheduler;
    }

    public record AuthzResponse(boolean allowed, String role, long serverSeq) {
    }

    public record ColdLoadResponse(String diagramId, String content, long serverSeq, long lastFlushedSeq) {
    }

    public record PersistRequest(String content, long serverSeq, String editorUserId) {
    }

    public record PersistResponse(boolean flushed, long serverSeq) {
    }

    /** Sidecar asks before applying a transaction: can this user perform this action? */
    @GetMapping("/diagrams/{diagramId}/authz")
    public ApiResponse<AuthzResponse> authzCheck(
            @RequestHeader(value = "X-Internal-Secret", required = false) String secret,
            @PathVariable String diagramId,
            @org.springframework.web.bind.annotation.RequestParam String userId,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "EDIT") String action) {
        requireSecret(secret);
        Diagram diagram = diagramRepository.findById(diagramId)
                .orElseThrow(() -> ApiException.notFound("Diagram not found: " + diagramId));
        Optional<EffectiveRole> role = permissionChecker.resolveEffectiveRole(userId, diagram);
        long seq = liveDocumentStore.peek(diagramId).map(LiveDocument::getServerSeq).orElse(diagram.getServerSeq());
        if (role.isEmpty()) {
            return ApiResponse.ok(new AuthzResponse(false, null, seq));
        }
        boolean allowed = switch (action == null ? "EDIT" : action.toUpperCase()) {
            case "VIEW" -> true;
            case "EDIT" -> role.get().isAtLeast(EffectiveRole.EDITOR);
            default -> role.get().isAtLeast(EffectiveRole.EDITOR);
        };
        return ApiResponse.ok(new AuthzResponse(allowed, role.get().name(), seq));
    }

    /** Cold-load: sidecar seeds its Y.Doc from DB content (temp-overlay applied server-side). */
    @GetMapping("/diagrams/{diagramId}/state")
    public ApiResponse<ColdLoadResponse> coldLoad(
            @RequestHeader(value = "X-Internal-Secret", required = false) String secret,
            @PathVariable String diagramId) {
        requireSecret(secret);
        LiveDocument doc = liveDocumentStore.withLock(diagramId,
                () -> liveDocumentStore.loadOrCreate(diagramId));
        return ApiResponse.ok(new ColdLoadResponse(diagramId, doc.getContentJson(),
                doc.getServerSeq(), doc.getLastFlushedSeq()));
    }

    /** Persist-state sink: sidecar pushes serialized RAM state; FlushScheduler writes DB (debounced when async). */
    @PostMapping("/diagrams/{diagramId}/persist")
    public ApiResponse<PersistResponse> persist(
            @RequestHeader(value = "X-Internal-Secret", required = false) String secret,
            @PathVariable String diagramId,
            @RequestBody PersistRequest req) {
        requireSecret(secret);
        if (req == null || req.content() == null) {
            throw ApiException.badRequest("content is required");
        }
        boolean flushed = liveDocumentStore.withLock(diagramId, () -> {
            LiveDocument doc = liveDocumentStore.loadOrCreate(diagramId);
            if (req.serverSeq() > doc.getServerSeq()) {
                doc.applyAccepted(req.content(), req.serverSeq(), req.editorUserId());
            } else if (req.serverSeq() == doc.getServerSeq()) {
                doc.setContentJson(req.content());
            }
            return flushScheduler.flushDiagram(diagramId);
        });
        long seq = liveDocumentStore.peek(diagramId).map(LiveDocument::getServerSeq).orElse(req.serverSeq());
        return ApiResponse.ok(new PersistResponse(flushed, seq));
    }

    private void requireSecret(String provided) {
        if (provided == null || internalSecret == null
                || !MessageDigest.isEqual(internalSecret.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8))) {
            throw ApiException.unauthorized("Invalid internal secret");
        }
    }
}
