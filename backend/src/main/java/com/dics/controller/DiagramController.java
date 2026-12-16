package com.dics.controller;

import com.dics.common.ApiException;
import com.dics.common.ApiResponse;
import com.dics.dto.DiagramDtos;
import com.dics.service.AutoSaveService;
import com.dics.service.DiagramStorageService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Diagram CRUD/storage boundary (M1/M2). Permission checks happen in the service
 * layer via PermissionChecker (BR-19). PUT /content delegates to AutoSaveService:
 * it persists current content only and never creates a version (BR-17).
 */
@RestController
@RequestMapping("/api/diagrams")
public class DiagramController {

    private final DiagramStorageService diagramStorageService;
    private final AutoSaveService autoSaveService;

    public DiagramController(DiagramStorageService diagramStorageService, AutoSaveService autoSaveService) {
        this.diagramStorageService = diagramStorageService;
        this.autoSaveService = autoSaveService;
    }

    @PostMapping
    public ApiResponse<DiagramDtos.DiagramDetailDto> create(
            @AuthenticationPrincipal String userId,
            @Valid @RequestBody DiagramDtos.CreateDiagramRequest req) {
        return ApiResponse.ok(diagramStorageService.createDiagram(userId, req));
    }

    @GetMapping
    public ApiResponse<java.util.List<DiagramDtos.DiagramSummaryDto>> list(
            @AuthenticationPrincipal String userId,
            @RequestParam(required = false) String search) {
        return ApiResponse.ok(diagramStorageService.listAccessible(userId, search));
    }

    @GetMapping("/{diagramId}")
    public ApiResponse<DiagramDtos.DiagramDetailDto> get(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId) {
        return ApiResponse.ok(diagramStorageService.getDiagram(userId, diagramId));
    }

    @PutMapping("/{diagramId}")
    public ApiResponse<DiagramDtos.DiagramDetailDto> rename(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId,
            @RequestBody DiagramDtos.UpdateDiagramRequest req) {
        return ApiResponse.ok(diagramStorageService.renameDiagram(userId, diagramId, req));
    }

    /**
     * Whole-document checkpoint ONLY (BR-17/24): requires expectedVersion +
     * expectedServerSeq, forbidden while a session is ACTIVE (409 otherwise).
     * Realtime edits never use this path; they go through Yjs/sidecar + FlushScheduler.
     */
    @PutMapping("/{diagramId}/content")
    public ApiResponse<DiagramDtos.DiagramDetailDto> saveContent(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId,
            @Valid @RequestBody DiagramDtos.SaveContentRequest req) {
        return ApiResponse.ok(autoSaveService.autoSaveChecked(userId, diagramId, req.content(),
                req.expectedVersion(), req.expectedServerSeq()));
    }

    @PostMapping("/import")
    public ApiResponse<DiagramDtos.DiagramDetailDto> importDiagram(
            @AuthenticationPrincipal String userId,
            @Valid @RequestBody DiagramDtos.ImportDiagramRequest req) {
        return ApiResponse.ok(diagramStorageService.importDiagram(userId, req));
    }

    @GetMapping("/{diagramId}/export")
    public ApiResponse<DiagramDtos.ExportDto> export(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId,
            @RequestParam(defaultValue = "JSON") String format) {
        if (!"JSON".equalsIgnoreCase(format)) {
            throw ApiException.badRequest("Only JSON export is supported server-side; PNG export is performed client-side (DEC-08)");
        }
        return ApiResponse.ok(diagramStorageService.exportDiagram(userId, diagramId));
    }

    @PatchMapping("/{diagramId}/settings")
    public ApiResponse<DiagramDtos.DiagramDetailDto> updateSettings(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId,
            @RequestBody DiagramDtos.SettingsRequest req) {
        return ApiResponse.ok(diagramStorageService.updateSettings(userId, diagramId, req));
    }

    @DeleteMapping("/{diagramId}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId) {
        diagramStorageService.deleteDiagram(userId, diagramId);
        return ApiResponse.ok(null, "Diagram deleted");
    }
}
