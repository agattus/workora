package com.workora.clients.web;

import com.workora.clients.dto.ClientDtos;
import com.workora.clients.service.ClientService;
import com.workora.common.api.ApiResponse;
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
@RequestMapping("/api/v1/clients")
public class ClientController {

    private final ClientService clientService;

    public ClientController(ClientService clientService) {
        this.clientService = clientService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('projects:read')")
    public ApiResponse<java.util.List<ClientDtos.ClientResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status
    ) {
        Page<ClientDtos.ClientResponse> result = clientService.list(page, Math.min(size, 100), q, status);
        return ApiResponse.ok(result.getContent(), clientService.meta(result));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('projects:read')")
    public ApiResponse<ClientDtos.ClientResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(clientService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('projects:write')")
    public ApiResponse<ClientDtos.ClientResponse> create(@Valid @RequestBody ClientDtos.SaveClientRequest request) {
        return ApiResponse.ok(clientService.create(request));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('projects:write')")
    public ApiResponse<ClientDtos.ClientResponse> update(@PathVariable UUID id,
                                                         @Valid @RequestBody ClientDtos.SaveClientRequest request) {
        return ApiResponse.ok(clientService.update(id, request));
    }
}
