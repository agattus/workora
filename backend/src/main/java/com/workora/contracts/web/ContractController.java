package com.workora.contracts.web;

import com.workora.common.api.ApiResponse;
import com.workora.contracts.dto.ContractDtos;
import com.workora.contracts.service.ContractService;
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

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/contracts")
public class ContractController {

    private final ContractService contractService;

    public ContractController(ContractService contractService) {
        this.contractService = contractService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('contracts:read')")
    public ApiResponse<java.util.List<ContractDtos.ContractResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String status
    ) {
        Page<ContractDtos.ContractResponse> result = contractService.list(page, Math.min(size, 100), projectId, status);
        return ApiResponse.ok(result.getContent(), contractService.meta(result));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('contracts:read')")
    public ApiResponse<ContractDtos.ContractResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(contractService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('contracts:write')")
    public ApiResponse<ContractDtos.ContractResponse> create(@Valid @RequestBody ContractDtos.SaveContractRequest request) {
        return ApiResponse.ok(contractService.create(request));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('contracts:write')")
    public ApiResponse<ContractDtos.ContractResponse> update(@PathVariable UUID id,
                                                             @Valid @RequestBody ContractDtos.SaveContractRequest request) {
        return ApiResponse.ok(contractService.update(id, request));
    }

    @PostMapping("/{id}/revisions")
    @PreAuthorize("hasAuthority('contracts:write')")
    public ApiResponse<ContractDtos.ContractResponse> revise(@PathVariable UUID id) {
        return ApiResponse.ok(contractService.revise(id));
    }
}
