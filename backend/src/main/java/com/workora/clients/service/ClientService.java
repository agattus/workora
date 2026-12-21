package com.workora.clients.service;

import com.workora.audit.AuditService;
import com.workora.clients.domain.Client;
import com.workora.clients.domain.ClientStatus;
import com.workora.clients.dto.ClientDtos;
import com.workora.clients.repo.ClientRepository;
import com.workora.common.api.PageMeta;
import com.workora.common.exception.ApiException;
import com.workora.projects.repo.ProjectRepository;
import com.workora.projects.service.ProjectAccess;
import com.workora.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ClientService {

    private final ClientRepository clientRepository;
    private final ProjectRepository projectRepository;
    private final ProjectAccess projectAccess;
    private final AuditService auditService;
    private final Clock clock;

    public ClientService(ClientRepository clientRepository, ProjectRepository projectRepository,
                         ProjectAccess projectAccess, AuditService auditService, Clock clock) {
        this.clientRepository = clientRepository;
        this.projectRepository = projectRepository;
        this.projectAccess = projectAccess;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<ClientDtos.ClientResponse> list(int page, int size, String query, String status) {
        UUID tenantId = TenantContext.requireTenantId();
        ClientStatus parsed = status == null || status.isBlank() ? null : parseStatus(status);
        PageRequest pageable = PageRequest.of(page, size, Sort.by("displayName").ascending());
        String q = query == null ? "" : query.trim();
        if (projectAccess.seesAllClients()) {
            Page<Client> result = q.isBlank()
                    ? clientRepository.findForTenant(tenantId, parsed, pageable)
                    : clientRepository.searchForTenant(tenantId, parsed, q, pageable);
            return result.map(this::toResponse);
        }
        List<UUID> clientIds = projectRepository.findVisibleClientIds(tenantId, TenantContext.require().membershipId());
        if (clientIds.isEmpty()) {
            return Page.empty(pageable);
        }
        Page<Client> result = q.isBlank()
                ? clientRepository.findVisible(tenantId, TenantContext.require().membershipId(), parsed, pageable)
                : clientRepository.searchVisible(tenantId, clientIds, parsed, q, pageable);
        return result.map(this::toResponse);
    }

    public PageMeta meta(Page<?> page) {
        return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ClientDtos.ClientResponse get(UUID id) {
        return toResponse(requireVisible(id));
    }

    @Transactional
    public ClientDtos.ClientResponse create(ClientDtos.SaveClientRequest request) {
        Instant now = clock.instant();
        Client client = new Client(UUID.randomUUID(), TenantContext.requireTenantId(), request.displayName().trim(), now);
        apply(client, request, now);
        clientRepository.save(client);
        auditService.record("CLIENT_CREATED", "client", client.getId(), Map.of("name", client.getDisplayName()));
        return toResponse(client);
    }

    @Transactional
    public ClientDtos.ClientResponse update(UUID id, ClientDtos.SaveClientRequest request) {
        Client client = requireVisible(id);
        if (request.version() == null || request.version() != client.getVersion()) {
            throw ApiException.conflict("STALE_VERSION", "This client was changed by someone else. Reload and try again.");
        }
        apply(client, request, clock.instant());
        auditService.record("CLIENT_UPDATED", "client", client.getId(), Map.of("name", client.getDisplayName()));
        return toResponse(client);
    }

    private Client requireVisible(UUID id) {
        Client client = clientRepository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> ApiException.notFound("Client not found"));
        if (projectAccess.seesAllClients()) {
            return client;
        }
        boolean visible = projectRepository.findVisibleClientIds(
                client.getTenantId(), TenantContext.require().membershipId()).contains(client.getId());
        if (!visible) {
            throw ApiException.notFound("Client not found");
        }
        return client;
    }

    private void apply(Client client, ClientDtos.SaveClientRequest request, Instant now) {
        client.setDisplayName(request.displayName().trim());
        client.setContactName(blankToNull(request.contactName()));
        client.setEmail(blankToNull(request.email()));
        client.setPhone(blankToNull(request.phone()));
        client.setBillingLine1(blankToNull(request.billingLine1()));
        client.setBillingLine2(blankToNull(request.billingLine2()));
        client.setBillingCity(blankToNull(request.billingCity()));
        client.setBillingState(blankToNull(request.billingState()));
        client.setBillingPostalCode(blankToNull(request.billingPostalCode()));
        client.setBillingCountry(blankToNull(request.billingCountry()));
        if (request.status() != null && !request.status().isBlank()) {
            client.setStatus(parseStatus(request.status()));
        }
        client.touch(now);
    }

    private ClientStatus parseStatus(String status) {
        try {
            return ClientStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Client status is invalid");
        }
    }

    private ClientDtos.ClientResponse toResponse(Client client) {
        return new ClientDtos.ClientResponse(
                client.getId(), client.getDisplayName(), client.getContactName(), client.getEmail(), client.getPhone(),
                client.getBillingLine1(), client.getBillingLine2(), client.getBillingCity(), client.getBillingState(),
                client.getBillingPostalCode(), client.getBillingCountry(), client.getStatus().name(),
                client.getUpdatedAt(), client.getVersion());
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
