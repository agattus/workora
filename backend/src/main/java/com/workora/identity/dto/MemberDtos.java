package com.workora.identity.dto;

import com.workora.identity.domain.InvitationStatus;
import com.workora.identity.domain.MembershipStatus;
import com.workora.identity.domain.RoleCode;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class MemberDtos {

    private MemberDtos() {
    }

    public record MemberResponse(
            UUID membershipId,
            UUID userId,
            String email,
            String fullName,
            String phone,
            RoleCode role,
            MembershipStatus status,
            Instant createdAt,
            boolean lastActiveOwner
    ) {
    }

    public record UpdateMemberRequest(
            RoleCode role,
            MembershipStatus status
    ) {
    }

    public record InviteRequest(
            @NotBlank @Email String email,
            @NotNull RoleCode role
    ) {
    }

    public record InvitationResponse(
            UUID id,
            String email,
            RoleCode role,
            InvitationStatus status,
            Instant expiresAt,
            Instant createdAt,
            String invitedByName,
            String deliveryStatus,
            String deliveryMessage,
            String developmentLink
    ) {
    }

    public record AcceptInvitationRequest(
            @NotBlank String token,
            @Size(max = 200) String fullName,
            @Size(min = 10, max = 72) String password
    ) {
    }

    public record InvitationPreview(
            String email,
            String companyName,
            RoleCode role,
            boolean accountExists,
            Instant expiresAt
    ) {
    }

    public record RoleResponse(RoleCode code, String name) {
    }
}
