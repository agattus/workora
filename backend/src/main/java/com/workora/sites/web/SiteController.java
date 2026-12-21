package com.workora.sites.web;

import com.workora.common.api.ApiResponse;
import com.workora.sites.dto.SiteDtos;
import com.workora.sites.service.SiteService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class SiteController {

    private final SiteService siteService;

    public SiteController(SiteService siteService) {
        this.siteService = siteService;
    }

    @GetMapping("/api/v1/sites")
    @PreAuthorize("hasAuthority('sites:read')")
    public ApiResponse<List<SiteDtos.SiteResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) Boolean assignedToMe
    ) {
        Page<SiteDtos.SiteResponse> result = siteService.list(
                page, Math.min(size, 100), q, status, projectId, assignedToMe);
        return ApiResponse.ok(result.getContent(), siteService.meta(result));
    }

    @GetMapping("/api/v1/projects/{projectId}/sites")
    @PreAuthorize("hasAuthority('sites:read')")
    public ApiResponse<List<SiteDtos.SiteResponse>> listForProject(
            @PathVariable UUID projectId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status
    ) {
        Page<SiteDtos.SiteResponse> result = siteService.list(
                page, Math.min(size, 100), q, status, projectId, null);
        return ApiResponse.ok(result.getContent(), siteService.meta(result));
    }

    @PostMapping("/api/v1/projects/{projectId}/sites")
    @PreAuthorize("hasAuthority('sites:create')")
    public ApiResponse<SiteDtos.SiteResponse> create(@PathVariable UUID projectId,
                                                     @Valid @RequestBody SiteDtos.SaveSiteRequest request) {
        return ApiResponse.ok(siteService.create(projectId, request));
    }

    @GetMapping("/api/v1/sites/{id}")
    @PreAuthorize("hasAuthority('sites:read')")
    public ApiResponse<SiteDtos.SiteResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(siteService.get(id));
    }

    @PatchMapping("/api/v1/sites/{id}")
    @PreAuthorize("hasAuthority('sites:write')")
    public ApiResponse<SiteDtos.SiteResponse> update(@PathVariable UUID id,
                                                     @Valid @RequestBody SiteDtos.SaveSiteRequest request) {
        return ApiResponse.ok(siteService.update(id, request));
    }

    @GetMapping("/api/v1/sites/{id}/assignments")
    @PreAuthorize("hasAuthority('sites:read')")
    public ApiResponse<List<SiteDtos.SiteAssignmentResponse>> assignments(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "true") boolean current
    ) {
        return ApiResponse.ok(siteService.assignments(id, current));
    }

    @PostMapping("/api/v1/sites/{id}/assignments")
    @PreAuthorize("hasAuthority('sites:assign')")
    public ApiResponse<SiteDtos.SiteAssignmentResponse> assign(
            @PathVariable UUID id,
            @Valid @RequestBody SiteDtos.AssignSiteRequest request
    ) {
        return ApiResponse.ok(siteService.assign(id, request));
    }

    @PostMapping("/api/v1/sites/{id}/assignments/{assignmentId}/end")
    @PreAuthorize("hasAuthority('sites:assign')")
    public ApiResponse<Void> end(
            @PathVariable UUID id,
            @PathVariable UUID assignmentId,
            @RequestBody(required = false) SiteDtos.EndAssignmentRequest request
    ) {
        siteService.endAssignment(id, assignmentId, request);
        return ApiResponse.ok(null);
    }
}
