package com.workora.workforce.web;

import com.workora.common.api.ApiResponse;
import com.workora.workforce.dto.WorkerDtos;
import com.workora.workforce.service.WorkerService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workers")
public class WorkerController {

    private final WorkerService workerService;

    public WorkerController(WorkerService workerService) {
        this.workerService = workerService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('workforce:read')")
    public ApiResponse<List<WorkerDtos.WorkerResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String employmentType
    ) {
        Page<WorkerDtos.WorkerResponse> result = workerService.list(
                page, Math.min(size, 100), q, status, employmentType);
        return ApiResponse.ok(result.getContent(), workerService.meta(result));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('workforce:read')")
    public ApiResponse<WorkerDtos.WorkerResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(workerService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('workforce:write')")
    public ApiResponse<WorkerDtos.WorkerResponse> create(@Valid @RequestBody WorkerDtos.SaveWorkerRequest request) {
        return ApiResponse.ok(workerService.create(request));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('workforce:write')")
    public ApiResponse<WorkerDtos.WorkerResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody WorkerDtos.PatchWorkerRequest request
    ) {
        return ApiResponse.ok(workerService.update(id, request));
    }
}
