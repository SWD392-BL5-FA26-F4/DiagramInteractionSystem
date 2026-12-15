package com.dics.controller;

import com.dics.common.ApiResponse;
import com.dics.dto.AccessDtos;
import com.dics.service.AccessService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/diagrams/{diagramId}")
public class DiagramAccessController {

    private final AccessService accessService;

    public DiagramAccessController(AccessService accessService) {
        this.accessService = accessService;
    }

    @GetMapping("/access")
    public ApiResponse<List<AccessDtos.AccessEntryDto>> listAccess(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId) {
        return ApiResponse.ok(accessService.listAccess(userId, diagramId));
    }

    @PostMapping("/access")
    public ApiResponse<AccessDtos.AccessEntryDto> grantAccess(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId,
            @Valid @RequestBody AccessDtos.GrantAccessRequest req) {
        return ApiResponse.ok(accessService.grantAccess(userId, diagramId, req));
    }

    @PutMapping("/access/{accessId}")
    public ApiResponse<AccessDtos.AccessEntryDto> changeAccess(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId,
            @PathVariable String accessId,
            @Valid @RequestBody AccessDtos.ChangeAccessRequest req) {
        return ApiResponse.ok(accessService.changeAccess(userId, diagramId, accessId, req));
    }

    @DeleteMapping("/access/{accessId}")
    public ApiResponse<Void> revokeAccess(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId,
            @PathVariable String accessId) {
        accessService.revokeAccess(userId, diagramId, accessId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/share-link")
    public ApiResponse<AccessDtos.ShareLinkDto> createShareLink(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId,
            @RequestBody(required = false) AccessDtos.ShareLinkRequest req) {
        String permission = req != null ? req.permission() : null;
        Integer expiresInHours = req != null ? req.expiresInHours() : null;
        return ApiResponse.ok(accessService.createShareLink(userId, diagramId, permission, expiresInHours));
    }

    @DeleteMapping("/share-link")
    public ApiResponse<Void> revokeShareLink(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId) {
        accessService.revokeShareLink(userId, diagramId);
        return ApiResponse.ok(null);
    }
}
