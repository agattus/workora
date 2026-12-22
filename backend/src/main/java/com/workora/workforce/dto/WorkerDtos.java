package com.workora.workforce.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class WorkerDtos {

    private WorkerDtos() {
    }

    public record SaveWorkerRequest(
            @NotBlank @Size(max = 64) String workerCode,
            @NotBlank @Size(max = 200) String fullName,
            @Size(max = 50) String phone,
            @Size(max = 320) String email,
            @Size(max = 120) String designation,
            @NotBlank String employmentType,
            String status,
            LocalDate joiningDate,
            UUID membershipId,
            @Size(max = 2000) String notes,
            Long version
    ) {
    }

    public record PatchWorkerRequest(
            @Size(max = 64) String workerCode,
            @Size(max = 200) String fullName,
            PatchValue<String> phone,
            PatchValue<String> email,
            PatchValue<String> designation,
            String employmentType,
            PatchValue<String> status,
            PatchValue<LocalDate> joiningDate,
            PatchValue<UUID> membershipId,
            PatchValue<String> notes,
            Long version
    ) {
    }

    public record WorkerResponse(
            UUID id,
            String workerCode,
            String fullName,
            String phone,
            String email,
            String designation,
            String employmentType,
            String status,
            LocalDate joiningDate,
            UUID membershipId,
            String membershipName,
            String membershipEmail,
            String notes,
            Instant updatedAt,
            long version
    ) {
    }
}
