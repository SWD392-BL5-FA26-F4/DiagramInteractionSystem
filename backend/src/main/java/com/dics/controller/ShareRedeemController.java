package com.dics.controller;

import com.dics.common.ApiResponse;
import com.dics.dto.AccessDtos;
import com.dics.service.AccessService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/share")
public class ShareRedeemController {

    private final AccessService accessService;

    public ShareRedeemController(AccessService accessService) {
        this.accessService = accessService;
    }

    @PostMapping("/redeem")
    public ApiResponse<AccessDtos.RedeemResponse> redeem(
            @AuthenticationPrincipal String userId,
            @Valid @RequestBody AccessDtos.RedeemRequest req) {
        return ApiResponse.ok(accessService.redeemShareLink(userId, req.token()));
    }

    @PostMapping("/invitation")
    public ApiResponse<AccessDtos.RedeemResponse> redeemInvitation(
            @AuthenticationPrincipal String userId,
            @Valid @RequestBody AccessDtos.InvitationRedeemRequest req) {
        return ApiResponse.ok(accessService.redeemInvitation(userId, req.token()));
    }
}
