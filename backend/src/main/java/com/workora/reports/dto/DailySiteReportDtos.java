package com.workora.reports.dto;

import com.workora.attendance.dto.AttendanceDtos;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class DailySiteReportDtos {

    private DailySiteReportDtos() {
    }

    public record SaveDailySiteReportRequest(
            @NotNull LocalDate reportDate,
            @Size(max = 80) String weather,
            @Size(max = 8000) String workDone,
            @Size(max = 4000) String plannedNextDay,
            @Size(max = 4000) String issues,
            @Size(max = 4000) String safetyNotes,
            @Min(0) @Max(99999) Integer labourCount,
            @Min(0) @Max(99999) Integer staffCount,
            @Min(0) @Max(99999) Integer visitorCount,
            Long version
    ) {
    }

    public record VersionedRequest(@NotNull Long version) {
    }

    public record ReviewRequest(
            @NotNull Long version,
            @Size(max = 2000) String note
    ) {
    }

    public record ReturnRequest(
            @NotNull Long version,
            @NotBlank @Size(max = 2000) String note
    ) {
    }

    public record DailySiteReportResponse(
            UUID id,
            UUID siteId,
            String siteCode,
            String siteName,
            UUID projectId,
            String projectNumber,
            String projectName,
            LocalDate reportDate,
            String status,
            String weather,
            String workDone,
            String plannedNextDay,
            String issues,
            String safetyNotes,
            Integer labourCount,
            Integer staffCount,
            Integer visitorCount,
            Instant submittedAt,
            UUID submittedByMembershipId,
            String submittedByName,
            Instant reviewedAt,
            UUID reviewedByMembershipId,
            String reviewedByName,
            String reviewNote,
            Instant lastReturnedAt,
            UUID lastReturnedByMembershipId,
            String lastReturnedByName,
            String lastReturnNote,
            List<Map<String, Object>> returnHistory,
            UUID createdByMembershipId,
            String createdByName,
            Instant updatedAt,
            long version,
            AttendanceDtos.AttendanceHeadcountSummary attendanceSummary
    ) {
    }
}
