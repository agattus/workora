package com.workora.identity.dto;

import com.workora.identity.domain.RoleCode;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record BootstrapRequest(
            @NotBlank @Size(max = 200) String companyName,
            @NotBlank @Size(max = 200) String ownerName,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 10, max = 72) String password
    ) {
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password,
            UUID tenantId
    ) {
    }

    public record SwitchTenantRequest(@jakarta.validation.constraints.NotNull UUID tenantId) {
    }

    public record PasswordResetRequest(@NotBlank @Email String email) {
    }

    public record PasswordResetConfirmRequest(
            @NotBlank String token,
            @NotBlank @Size(min = 10, max = 72) String password
    ) {
    }

    public record TokenResponse(
            String accessToken,
            String tokenType,
            long expiresInSeconds,
            SessionUser user
    ) {
    }

    public record SessionUser(
            UUID id,
            String email,
            String fullName,
            UUID tenantId,
            String tenantName,
            UUID membershipId,
            RoleCode role,
            List<String> permissions,
            List<MembershipSummary> memberships
    ) {
    }

    public record MembershipSummary(UUID tenantId, String tenantName, RoleCode role, String status) {
    }

    public record BootstrapStatus(boolean enabled, boolean available) {
    }

    public record LinkResponse(String message, String developmentLink) {
    }
}
