package com.workora.attendance.dto;

import com.workora.attendance.domain.AttendanceStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AttendanceDtos {

    private AttendanceDtos() {
    }

    public record AttendanceEntryRequest(
            @NotNull UUID workerId,
            @NotNull AttendanceStatus status,
            @Size(max = 500) String remarks
    ) {
    }

    public record CreateAttendanceRequest(
            @NotNull LocalDate attendanceDate,
            List<@Valid AttendanceEntryRequest> entries
    ) {
    }

    public record SaveAttendanceRequest(
            @NotNull List<@Valid AttendanceEntryRequest> entries,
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

    public record AttendanceHeadcountSummary(
            UUID attendanceSheetId,
            String attendanceStatus,
            int presentCount,
            int absentCount,
            int halfDayCount,
            int leaveCount,
            BigDecimal effectiveHeadcount,
            String source
    ) {
    }

    public record WorkerAttendanceResponse(
            UUID workerId,
            String workerCode,
            String fullName,
            String employmentType,
            String workerStatus,
            String status,
            String remarks
    ) {
    }

    public record AttendanceSheetResponse(
            UUID id,
            UUID siteId,
            String siteCode,
            String siteName,
            UUID projectId,
            String projectNumber,
            String projectName,
            LocalDate attendanceDate,
            String status,
            AttendanceHeadcountSummary summary,
            List<WorkerAttendanceResponse> entries,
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
            long version
    ) {
    }
}
