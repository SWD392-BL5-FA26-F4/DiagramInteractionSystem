package com.dics.controller;

import com.dics.common.ApiResponse;
import com.dics.dto.VersionDtos;
import com.dics.service.VersionService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/diagrams/{diagramId}/versions")
public class DiagramVersionController {

    private final VersionService versionService;

    public DiagramVersionController(VersionService versionService) {
        this.versionService = versionService;
    }

    @PostMapping
    public ApiResponse<VersionDtos.VersionSummaryDto> createSnapshot(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId,
            @RequestBody(required = false) VersionDtos.CreateSnapshotRequest req) {
        String description = req != null ? req.description() : null;
        return ApiResponse.ok(versionService.createSnapshot(userId, diagramId, description));
    }

    @GetMapping
    public ApiResponse<List<VersionDtos.VersionSummaryDto>> list(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId) {
        return ApiResponse.ok(versionService.listVersions(userId, diagramId));
    }

    /** Declared before /{versionId} so "compare" is not captured as a version id. */
    @GetMapping("/compare")
    public ApiResponse<VersionDtos.CompareResponse> compare(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId,
            @RequestParam String from,
            @RequestParam String to) {
        return ApiResponse.ok(versionService.compareVersions(userId, diagramId, from, to));
    }

    @GetMapping("/{versionId}")
    public ApiResponse<VersionDtos.VersionDetailDto> get(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId,
            @PathVariable String versionId) {
        return ApiResponse.ok(versionService.getVersion(userId, diagramId, versionId));
    }

    @PostMapping("/{versionId}/restore")
    public ApiResponse<VersionDtos.VersionSummaryDto> restore(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId,
            @PathVariable String versionId) {
        return ApiResponse.ok(versionService.restoreAsNewVersion(userId, diagramId, versionId));
    }
}
