package com.workora.sites.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class SiteDtos {

    private SiteDtos() {
    }

    public record SaveSiteRequest(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{2,64}$",
                    message = "Site code must be 2–64 letters, numbers, dots, underscores, or hyphens")
            String siteCode,
            @Size(max = 4000) String description,
            @Size(max = 200) String addressLine1,
            @Size(max = 200) String addressLine2,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            @Size(max = 32) String postalCode,
            @Size(max = 100) String country,
            @Size(max = 200) String locationLabel,
            @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
            String status,
            LocalDate startDate,
            LocalDate expectedCompletionDate,
            Long version
    ) {
    }

    public record AssignSiteRequest(
            @NotNull UUID membershipId,
            @NotBlank String assignment,
            @Size(max = 500) String note
    ) {
    }

    public record EndAssignmentRequest(
            @Size(max = 500) String note
    ) {
    }

    public record SiteResponse(
            UUID id,
            UUID projectId,
            String projectNumber,
            String projectName,
            String name,
            String siteCode,
            String description,
            String addressLine1,
            String addressLine2,
            String city,
            String state,
            String postalCode,
            String country,
            String locationLabel,
            BigDecimal latitude,
            BigDecimal longitude,
            String status,
            LocalDate startDate,
            LocalDate expectedCompletionDate,
            List<CurrentAssignment> currentAssignments,
            Instant updatedAt,
            long version
    ) {
    }

    public record CurrentAssignment(
            UUID assignmentId,
            UUID membershipId,
            String fullName,
            String assignment
    ) {
    }

    public record SiteAssignmentResponse(
            UUID id,
            UUID siteId,
            UUID membershipId,
            String fullName,
            String email,
            String assignment,
            Instant startsAt,
            Instant endsAt,
            UUID assignedByMembershipId,
            String assignedByName,
            UUID endedByMembershipId,
            String endedByName,
            String endReason,
            String note,
            boolean current
    ) {
    }
}
