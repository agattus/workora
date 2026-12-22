package com.workora.attendance.web;

import com.workora.attendance.dto.AttendanceDtos;
import com.workora.attendance.service.AttendanceService;
import com.workora.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @GetMapping("/api/v1/attendance")
    @PreAuthorize("hasAuthority('attendance:read')")
    public ApiResponse<List<AttendanceDtos.AttendanceSheetResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID siteId,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Boolean assignedToMe
    ) {
        Page<AttendanceDtos.AttendanceSheetResponse> result = attendanceService.list(
                page, Math.min(size, 100), q, status, siteId, projectId, from, to, assignedToMe);
        return ApiResponse.ok(result.getContent(), attendanceService.meta(result));
    }

    @GetMapping("/api/v1/sites/{siteId}/attendance")
    @PreAuthorize("hasAuthority('attendance:read')")
    public ApiResponse<List<AttendanceDtos.AttendanceSheetResponse>> listForSite(
            @PathVariable UUID siteId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        Page<AttendanceDtos.AttendanceSheetResponse> result = attendanceService.list(
                page, Math.min(size, 100), q, status, siteId, null, from, to, null);
        return ApiResponse.ok(result.getContent(), attendanceService.meta(result));
    }

    @PostMapping("/api/v1/sites/{siteId}/attendance")
    @PreAuthorize("hasAuthority('attendance:submit')")
    public ApiResponse<AttendanceDtos.AttendanceSheetResponse> create(
            @PathVariable UUID siteId,
            @Valid @RequestBody AttendanceDtos.CreateAttendanceRequest request
    ) {
        return ApiResponse.ok(attendanceService.create(siteId, request));
    }

    @GetMapping("/api/v1/attendance/{id}")
    @PreAuthorize("hasAuthority('attendance:read')")
    public ApiResponse<AttendanceDtos.AttendanceSheetResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(attendanceService.get(id));
    }

    @PatchMapping("/api/v1/attendance/{id}")
    @PreAuthorize("hasAuthority('attendance:submit')")
    public ApiResponse<AttendanceDtos.AttendanceSheetResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody AttendanceDtos.SaveAttendanceRequest request
    ) {
        return ApiResponse.ok(attendanceService.update(id, request));
    }

    @PostMapping("/api/v1/attendance/{id}/submit")
    @PreAuthorize("hasAuthority('attendance:submit')")
    public ApiResponse<AttendanceDtos.AttendanceSheetResponse> submit(
            @PathVariable UUID id,
            @Valid @RequestBody AttendanceDtos.VersionedRequest request
    ) {
        return ApiResponse.ok(attendanceService.submit(id, request));
    }

    @PostMapping("/api/v1/attendance/{id}/review")
    @PreAuthorize("hasAuthority('attendance:review')")
    public ApiResponse<AttendanceDtos.AttendanceSheetResponse> review(
            @PathVariable UUID id,
            @Valid @RequestBody AttendanceDtos.ReviewRequest request
    ) {
        return ApiResponse.ok(attendanceService.review(id, request));
    }

    @PostMapping("/api/v1/attendance/{id}/return")
    @PreAuthorize("hasAuthority('attendance:review')")
    public ApiResponse<AttendanceDtos.AttendanceSheetResponse> returnSheet(
            @PathVariable UUID id,
            @Valid @RequestBody AttendanceDtos.ReturnRequest request
    ) {
        return ApiResponse.ok(attendanceService.returnSheet(id, request));
    }
}
