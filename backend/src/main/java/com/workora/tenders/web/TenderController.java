package com.workora.tenders.web;

import com.workora.common.api.ApiResponse;
import com.workora.tenders.dto.TenderDtos;
import com.workora.tenders.service.TenderService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenders")
public class TenderController {

    private final TenderService tenderService;

    public TenderController(TenderService tenderService) {
        this.tenderService = tenderService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('tenders:read')")
    public ApiResponse<List<TenderDtos.TenderListItem>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate deadlineFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate deadlineTo
    ) {
        Page<TenderDtos.TenderListItem> result = tenderService.list(
                page, Math.min(size, 100), q, status, deadlineFrom, deadlineTo);
        return ApiResponse.ok(result.getContent(), tenderService.meta(result));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('tenders:write')")
    public ApiResponse<TenderDtos.TenderResponse> create(@Valid @RequestBody TenderDtos.SaveTenderRequest request) {
        return ApiResponse.ok(tenderService.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('tenders:read')")
    public ApiResponse<TenderDtos.TenderResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(tenderService.get(id));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('tenders:write')")
    public ApiResponse<TenderDtos.TenderResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody TenderDtos.SaveTenderRequest request
    ) {
        return ApiResponse.ok(tenderService.update(id, request));
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasAuthority('tenders:manage_status')")
    public ApiResponse<TenderDtos.TenderResponse> changeStatus(
            @PathVariable UUID id,
            @Valid @RequestBody TenderDtos.ChangeStatusRequest request
    ) {
        return ApiResponse.ok(tenderService.changeStatus(id, request));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAuthority('tenders:read')")
    public ApiResponse<List<TenderDtos.StatusHistoryItem>> history(@PathVariable UUID id) {
        return ApiResponse.ok(tenderService.history(id));
    }

    @GetMapping("/{id}/requirements")
    @PreAuthorize("hasAuthority('tenders:read')")
    public ApiResponse<List<TenderDtos.RequirementResponse>> listRequirements(@PathVariable UUID id) {
        return ApiResponse.ok(tenderService.listRequirements(id));
    }

    @PostMapping("/{id}/requirements")
    @PreAuthorize("hasAuthority('tenders:write')")
    public ApiResponse<TenderDtos.RequirementResponse> createRequirement(
            @PathVariable UUID id,
            @Valid @RequestBody TenderDtos.SaveRequirementRequest request
    ) {
        return ApiResponse.ok(tenderService.createRequirement(id, request));
    }

    @PatchMapping("/{id}/requirements/{requirementId}")
    @PreAuthorize("hasAuthority('tenders:write')")
    public ApiResponse<TenderDtos.RequirementResponse> updateRequirement(
            @PathVariable UUID id,
            @PathVariable UUID requirementId,
            @Valid @RequestBody TenderDtos.SaveRequirementRequest request
    ) {
        return ApiResponse.ok(tenderService.updateRequirement(id, requirementId, request));
    }

    @DeleteMapping("/{id}/requirements/{requirementId}")
    @PreAuthorize("hasAuthority('tenders:write')")
    public ApiResponse<Void> deleteRequirement(@PathVariable UUID id, @PathVariable UUID requirementId) {
        tenderService.deleteRequirement(id, requirementId);
        return ApiResponse.ok(null);
    }
}
