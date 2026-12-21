package com.workora.projects.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class ProjectDtos {

    private ProjectDtos() {
    }

    public record SaveProjectRequest(
            @NotBlank @Size(max = 64) String projectNumber,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 4000) String description,
            @NotNull UUID clientId,
            String status,
            UUID managerMembershipId,
            LocalDate plannedStartDate,
            LocalDate plannedCompletionDate,
            Long version
    ) {
    }

    public record ProjectResponse(
            UUID id,
            String projectNumber,
            String name,
            String description,
            UUID clientId,
            String clientName,
            String status,
            UUID managerMembershipId,
            String managerName,
            LocalDate plannedStartDate,
            LocalDate plannedCompletionDate,
            Instant updatedAt,
            long version
    ) {
    }

    public record AssignMemberRequest(
            @NotNull UUID membershipId,
            @NotBlank String assignment,
            boolean primary
    ) {
    }

    public record ProjectMemberResponse(
            UUID id,
            UUID membershipId,
            String fullName,
            String email,
            String assignment,
            boolean primary
    ) {
    }
}
