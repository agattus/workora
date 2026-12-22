package com.workora.reports.web;

import com.workora.common.api.ApiResponse;
import com.workora.reports.dto.DailySiteReportDtos;
import com.workora.reports.service.DailySiteReportService;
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
public class DailySiteReportController {

    private final DailySiteReportService reportService;

    public DailySiteReportController(DailySiteReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/api/v1/daily-reports")
    @PreAuthorize("hasAuthority('reports:read')")
    public ApiResponse<List<DailySiteReportDtos.DailySiteReportResponse>> list(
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
        Page<DailySiteReportDtos.DailySiteReportResponse> result = reportService.list(
                page, Math.min(size, 100), q, status, siteId, projectId, from, to, assignedToMe);
        return ApiResponse.ok(result.getContent(), reportService.meta(result));
    }

    @GetMapping("/api/v1/sites/{siteId}/daily-reports")
    @PreAuthorize("hasAuthority('reports:read')")
    public ApiResponse<List<DailySiteReportDtos.DailySiteReportResponse>> listForSite(
            @PathVariable UUID siteId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        Page<DailySiteReportDtos.DailySiteReportResponse> result = reportService.list(
                page, Math.min(size, 100), q, status, siteId, null, from, to, null);
        return ApiResponse.ok(result.getContent(), reportService.meta(result));
    }

    @PostMapping("/api/v1/sites/{siteId}/daily-reports")
    @PreAuthorize("hasAuthority('reports:submit')")
    public ApiResponse<DailySiteReportDtos.DailySiteReportResponse> create(
            @PathVariable UUID siteId,
            @Valid @RequestBody DailySiteReportDtos.SaveDailySiteReportRequest request
    ) {
        return ApiResponse.ok(reportService.create(siteId, request));
    }

    @GetMapping("/api/v1/daily-reports/{id}")
    @PreAuthorize("hasAuthority('reports:read')")
    public ApiResponse<DailySiteReportDtos.DailySiteReportResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(reportService.get(id));
    }

    @PatchMapping("/api/v1/daily-reports/{id}")
    @PreAuthorize("hasAuthority('reports:submit')")
    public ApiResponse<DailySiteReportDtos.DailySiteReportResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody DailySiteReportDtos.SaveDailySiteReportRequest request
    ) {
        return ApiResponse.ok(reportService.update(id, request));
    }

    @PostMapping("/api/v1/daily-reports/{id}/submit")
    @PreAuthorize("hasAuthority('reports:submit')")
    public ApiResponse<DailySiteReportDtos.DailySiteReportResponse> submit(
            @PathVariable UUID id,
            @Valid @RequestBody DailySiteReportDtos.VersionedRequest request
    ) {
        return ApiResponse.ok(reportService.submit(id, request));
    }

    @PostMapping("/api/v1/daily-reports/{id}/review")
    @PreAuthorize("hasAuthority('reports:review')")
    public ApiResponse<DailySiteReportDtos.DailySiteReportResponse> review(
            @PathVariable UUID id,
            @Valid @RequestBody DailySiteReportDtos.ReviewRequest request
    ) {
        return ApiResponse.ok(reportService.review(id, request));
    }

    @PostMapping("/api/v1/daily-reports/{id}/return")
    @PreAuthorize("hasAuthority('reports:review')")
    public ApiResponse<DailySiteReportDtos.DailySiteReportResponse> returnReport(
            @PathVariable UUID id,
            @Valid @RequestBody DailySiteReportDtos.ReturnRequest request
    ) {
        return ApiResponse.ok(reportService.returnReport(id, request));
    }
}
