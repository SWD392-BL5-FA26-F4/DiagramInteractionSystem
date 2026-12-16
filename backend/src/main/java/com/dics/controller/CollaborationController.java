package com.dics.controller;

import com.dics.common.ApiResponse;
import com.dics.dto.CollaborationDtos;
import com.dics.entity.DiagramSession;
import com.dics.entity.SessionParticipant;
import com.dics.service.CollaborationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/diagrams/{diagramId}/sessions")
public class CollaborationController {

    private final CollaborationService collaborationService;

    public CollaborationController(CollaborationService collaborationService) {
        this.collaborationService = collaborationService;
    }

    @PostMapping("/join")
    public ApiResponse<CollaborationDtos.JoinResponse> join(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId) {
        SessionParticipant participant = collaborationService.joinSession(userId, diagramId);
        String status = collaborationService.getActiveSession(diagramId)
                .map(s -> s.getStatus() != null ? s.getStatus().name() : null)
                .orElse(null);
        long[] seqs = collaborationService.joinSeqSnapshot(diagramId);
        return ApiResponse.ok(new CollaborationDtos.JoinResponse(
                participant.getSessionId(),
                participant.getId(),
                participant.getRole(),
                status,
                seqs[0],
                seqs[1]));
    }

    @PostMapping("/leave")
    public ApiResponse<Void> leave(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId) {
        collaborationService.leaveSession(userId, diagramId);
        return ApiResponse.ok(null);
    }

    @GetMapping("/active")
    public ApiResponse<CollaborationDtos.SessionDto> active(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId) {
        // joinSession-style view check is enforced by service when session exists;
        // when none exists return null data per contract.
        var sessionOpt = collaborationService.getActiveSession(diagramId);
        if (sessionOpt.isEmpty()) {
            return ApiResponse.ok(null);
        }
        DiagramSession session = sessionOpt.get();
        return ApiResponse.ok(collaborationService.toSessionDto(session));
    }

    @PostMapping("/end")
    public ApiResponse<Void> end(
            @AuthenticationPrincipal String userId,
            @PathVariable String diagramId) {
        collaborationService.endSessionByOwner(userId, diagramId);
        return ApiResponse.ok(null);
    }
}
