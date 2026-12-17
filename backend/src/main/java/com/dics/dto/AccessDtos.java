package com.dics.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public final class AccessDtos {

    private AccessDtos() {
    }

    public record GrantAccessRequest(
            @NotBlank @Email String email,
            @NotBlank String permission) {
    }

    public record ChangeAccessRequest(
            @NotBlank String permission) {
    }

    public record AccessEntryDto(
            String accessId,
            String diagramId,
            String userId,
            String fullName,
            String email,
            String permission,
            Instant grantedAt,
            String status) {
    }

    public record ShareLinkDto(
            String token,
            String permission,
            Instant expiresAt,
            String sharePath) {
    }

    public record ShareLinkRequest(
            String permission,
            Integer expiresInHours) {
    }

    public record RedeemRequest(
            @NotBlank String token) {
    }

    public record InvitationRedeemRequest(
            @NotBlank String token) {
    }

    public record RedeemResponse(
            String diagramId,
            String permission,
            String myRole) {
    }
}
