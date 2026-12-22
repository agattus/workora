package com.workora.tenders.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class TenderDtos {

    private TenderDtos() {
    }

    public record SaveTenderRequest(
            @Size(max = 80) String tenderReference,
            @NotBlank @Size(max = 300) String title,
            @Size(max = 8000) String description,
            @Size(max = 200) String issuingOrganization,
            @Size(max = 200) String department,
            @Size(max = 200) String location,
            @Size(max = 80) String industry,
            String tenderType,
            String estimatedValue,
            String currency,
            String emdAmount,
            String tenderFee,
            LocalDate publicationDate,
            LocalDate documentDownloadDeadline,
            LocalDate clarificationDeadline,
            LocalDate submissionDeadline,
            LocalDate openingDate,
            @Size(max = 120) String expectedCompletionPeriod,
            @Size(max = 4000) String internalNotes,
            Map<String, Object> industryDetails,
            Long version
    ) {
    }

    public record ChangeStatusRequest(
            @NotBlank String status,
            boolean reopen,
            @Size(max = 2000) String reason,
            @NotNull Long version
    ) {
    }

    public record SaveRequirementRequest(
            @NotBlank @Size(max = 300) String title,
            @Size(max = 4000) String description,
            @NotBlank String category,
            Boolean mandatory,
            String status,
            @Size(max = 2000) String notes,
            UUID supportingDocumentId,
            Long version
    ) {
    }

    public record TenderListItem(
            UUID id,
            String tenderReference,
            String title,
            String issuingOrganization,
            String location,
            String industry,
            String tenderType,
            String currency,
            String estimatedValue,
            LocalDate submissionDeadline,
            String status,
            Instant updatedAt,
            long version
    ) {
    }

    public record TenderResponse(
            UUID id,
            String tenderReference,
            String title,
            String description,
            String issuingOrganization,
            String department,
            String location,
            String industry,
            String tenderType,
            String currency,
            String estimatedValue,
            String emdAmount,
            String tenderFee,
            LocalDate publicationDate,
            LocalDate documentDownloadDeadline,
            LocalDate clarificationDeadline,
            LocalDate submissionDeadline,
            LocalDate openingDate,
            String expectedCompletionPeriod,
            String status,
            String internalNotes,
            Map<String, Object> industryDetails,
            List<String> allowedTransitions,
            boolean reopenAllowed,
            boolean editable,
            boolean checklistEditable,
            UUID createdByMembershipId,
            String createdByName,
            UUID updatedByMembershipId,
            String updatedByName,
            Instant createdAt,
            Instant updatedAt,
            long version
    ) {
    }

    public record StatusHistoryItem(
            UUID id,
            String fromStatus,
            String toStatus,
            boolean reopen,
            String reason,
            UUID actorMembershipId,
            String actorName,
            Instant createdAt
    ) {
    }

    public record RequirementResponse(
            UUID id,
            UUID tenderId,
            String title,
            String description,
            String category,
            boolean mandatory,
            String status,
            String notes,
            UUID supportingDocumentId,
            String supportingDocumentName,
            Instant updatedAt,
            long version
    ) {
    }
}
