package com.workora.projects.web;

import com.workora.common.api.ApiResponse;
import com.workora.projects.dto.ProjectDtos;
import com.workora.projects.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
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

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('projects:read')")
    public ApiResponse<java.util.List<ProjectDtos.ProjectResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID clientId
    ) {
        Page<ProjectDtos.ProjectResponse> result = projectService.list(page, Math.min(size, 100), q, status, clientId);
        return ApiResponse.ok(result.getContent(), projectService.meta(result));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('projects:read')")
    public ApiResponse<ProjectDtos.ProjectResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(projectService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('projects:write')")
    public ApiResponse<ProjectDtos.ProjectResponse> create(@Valid @RequestBody ProjectDtos.SaveProjectRequest request) {
        return ApiResponse.ok(projectService.create(request));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('projects:write')")
    public ApiResponse<ProjectDtos.ProjectResponse> update(@PathVariable UUID id,
                                                           @Valid @RequestBody ProjectDtos.SaveProjectRequest request) {
        return ApiResponse.ok(projectService.update(id, request));
    }

    @GetMapping("/{id}/members")
    @PreAuthorize("hasAuthority('projects:read')")
    public ApiResponse<java.util.List<ProjectDtos.ProjectMemberResponse>> members(@PathVariable UUID id) {
        return ApiResponse.ok(projectService.members(id));
    }

    @PostMapping("/{id}/members")
    @PreAuthorize("hasAuthority('projects:write')")
    public ApiResponse<ProjectDtos.ProjectMemberResponse> assign(@PathVariable UUID id,
                                                                 @Valid @RequestBody ProjectDtos.AssignMemberRequest request) {
        return ApiResponse.ok(projectService.assign(id, request));
    }

    @DeleteMapping("/{id}/members/{membershipId}")
    @PreAuthorize("hasAuthority('projects:write')")
    public ApiResponse<Void> removeMember(@PathVariable UUID id, @PathVariable UUID membershipId) {
        projectService.removeMember(id, membershipId);
        return ApiResponse.ok(null);
    }
}
