package com.workora.contracts.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class ContractDtos {

    private ContractDtos() {
    }

    public record SaveContractRequest(
            @NotNull UUID projectId,
            @NotBlank @Size(max = 64) String contractNumber,
            @NotBlank @Size(max = 80) String contractType,
            @NotBlank String currency,
            @NotBlank String originalValue,
            LocalDate awardDate,
            LocalDate commencementDate,
            LocalDate completionDate,
            String status,
            Long version
    ) {
    }

    public record ContractResponse(
            UUID id,
            UUID projectId,
            String projectNumber,
            String projectName,
            String contractNumber,
            int revisionNumber,
            UUID supersedesContractId,
            String contractType,
            String currency,
            String originalValue,
            String revisedValue,
            LocalDate awardDate,
            LocalDate commencementDate,
            LocalDate completionDate,
            String status,
            Instant updatedAt,
            long version
    ) {
    }
}
