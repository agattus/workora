package com.workora.contracts.service;

import com.workora.audit.AuditService;
import com.workora.common.api.PageMeta;
import com.workora.common.exception.ApiException;
import com.workora.common.money.MoneyStrings;
import com.workora.contracts.domain.Contract;
import com.workora.contracts.domain.ContractStatus;
import com.workora.contracts.dto.ContractDtos;
import com.workora.contracts.repo.ContractRepository;
import com.workora.projects.domain.Project;
import com.workora.projects.service.ProjectAccess;
import com.workora.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class ContractService {

    private final ContractRepository contractRepository;
    private final ProjectAccess projectAccess;
    private final AuditService auditService;
    private final Clock clock;

    public ContractService(ContractRepository contractRepository, ProjectAccess projectAccess, AuditService auditService,
                           Clock clock) {
        this.contractRepository = contractRepository;
        this.projectAccess = projectAccess;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<ContractDtos.ContractResponse> list(int page, int size, UUID projectId, String status) {
        if (projectId != null) {
            projectAccess.requireProject(projectId);
        }
        UUID tenantId = TenantContext.requireTenantId();
        ContractStatus parsed = blank(status) ? null : parseStatus(status);
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Order.asc("contractNumber"), Sort.Order.desc("revisionNumber")));
        Page<Contract> result = projectAccess.seesAllProjects()
                ? contractRepository.findForTenant(tenantId, projectId, parsed, pageable)
                : contractRepository.findAssigned(tenantId, TenantContext.require().membershipId(), projectId, parsed, pageable);
        return result.map(this::toResponse);
    }

    public PageMeta meta(Page<?> page) {
        return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ContractDtos.ContractResponse get(UUID id) {
        return toResponse(requireContract(id));
    }

    @Transactional
    public ContractDtos.ContractResponse create(ContractDtos.SaveContractRequest request) {
        Project project = projectAccess.requireProject(request.projectId());
        Instant now = clock.instant();
        Contract contract = new Contract(UUID.randomUUID(), project.getTenantId(), project.getId(),
                request.contractNumber().trim(), 1, now);
        applyCommercial(contract, request, true);
        if (!blank(request.status())) {
            contract.setStatus(parseStatus(request.status()));
        }
        if (contract.getStatus() == ContractStatus.SUPERSEDED) {
            throw ApiException.badRequest("VALIDATION_ERROR", "A new contract cannot start as superseded");
        }
        activateIfNeeded(contract, now);
        contractRepository.save(contract);
        auditService.record("CONTRACT_CREATED", "contract", contract.getId(),
                Map.of("number", contract.getContractNumber(), "revision", contract.getRevisionNumber()));
        return toResponse(contract);
    }

    @Transactional
    public ContractDtos.ContractResponse update(UUID id, ContractDtos.SaveContractRequest request) {
        Contract contract = requireContract(id);
        if (request.version() == null || request.version() != contract.getVersion()) {
            throw ApiException.conflict("STALE_VERSION", "This contract was changed by someone else. Reload and try again.");
        }
        if (!contract.getProjectId().equals(request.projectId())) {
            throw ApiException.badRequest("VALIDATION_ERROR", "A contract cannot be moved to another project");
        }
        boolean commercial = !contract.commercialFieldsLocked();
        if (!commercial && commercialChange(contract, request)) {
            throw ApiException.conflict("REVISION_REQUIRED", "Commercial terms on this revision are locked. Create a new revision.");
        }
        applyCommercial(contract, request, commercial);
        if (!blank(request.status())) {
            ContractStatus next = parseStatus(request.status());
            if (next == ContractStatus.SUPERSEDED) {
                throw ApiException.badRequest("VALIDATION_ERROR", "Supersede a contract by activating a newer revision");
            }
            contract.setStatus(next);
            activateIfNeeded(contract, clock.instant());
        }
        contract.touch(clock.instant());
        auditService.record("CONTRACT_UPDATED", "contract", contract.getId(),
                Map.of("number", contract.getContractNumber(), "status", contract.getStatus().name()));
        return toResponse(contract);
    }

    @Transactional
    public ContractDtos.ContractResponse revise(UUID id) {
        Contract current = requireContract(id);
        Instant now = clock.instant();
        int nextRevision = contractRepository.maxRevision(current.getTenantId(), current.getProjectId(), current.getContractNumber()) + 1;
        Contract revision = new Contract(UUID.randomUUID(), current.getTenantId(), current.getProjectId(),
                current.getContractNumber(), nextRevision, now);
        revision.setSupersedesContractId(current.getId());
        revision.setContractType(current.getContractType());
        revision.setCurrency(current.getCurrency());
        revision.setOriginalValue(current.getOriginalValue());
        revision.setRevisedValue(current.getRevisedValue());
        revision.setAwardDate(current.getAwardDate());
        revision.setCommencementDate(current.getCommencementDate());
        revision.setCompletionDate(current.getCompletionDate());
        contractRepository.save(revision);
        auditService.record("CONTRACT_REVISED", "contract", revision.getId(),
                Map.of("supersedes", current.getId().toString(), "revision", nextRevision));
        return toResponse(revision);
    }

    private void activateIfNeeded(Contract contract, Instant now) {
        if (contract.getStatus() != ContractStatus.ACTIVE) {
            return;
        }
        contract.setStatus(ContractStatus.DRAFT);
        contractRepository.findByTenantIdAndProjectIdAndContractNumberAndStatus(
                        contract.getTenantId(), contract.getProjectId(), contract.getContractNumber(), ContractStatus.ACTIVE)
                .filter(existing -> !existing.getId().equals(contract.getId()))
                .ifPresent(existing -> {
                    existing.setStatus(ContractStatus.SUPERSEDED);
                    existing.touch(now);
                    contractRepository.saveAndFlush(existing);
                });
        contract.setStatus(ContractStatus.ACTIVE);
    }

    private void applyCommercial(Contract contract, ContractDtos.SaveContractRequest request, boolean allowCommercial) {
        ensureDates(request.commencementDate(), request.completionDate());
        if (allowCommercial) {
            BigDecimal original = MoneyStrings.parse(request.originalValue(), "Contract value");
            contract.setContractNumber(request.contractNumber().trim());
            contract.setContractType(request.contractType().trim());
            contract.setCurrency(MoneyStrings.currency(request.currency()));
            contract.setOriginalValue(original);
            contract.setRevisedValue(original);
            contract.setAwardDate(request.awardDate());
            contract.setCommencementDate(request.commencementDate());
            contract.setCompletionDate(request.completionDate());
        }
        contract.touch(clock.instant());
    }

    private boolean commercialChange(Contract contract, ContractDtos.SaveContractRequest request) {
        BigDecimal original = MoneyStrings.parse(request.originalValue(), "Contract value");
        return !contract.getContractNumber().equals(request.contractNumber().trim())
                || !contract.getContractType().equals(request.contractType().trim())
                || !contract.getCurrency().equals(MoneyStrings.currency(request.currency()))
                || contract.getOriginalValue().compareTo(original) != 0
                || !java.util.Objects.equals(contract.getAwardDate(), request.awardDate())
                || !java.util.Objects.equals(contract.getCommencementDate(), request.commencementDate())
                || !java.util.Objects.equals(contract.getCompletionDate(), request.completionDate());
    }

    private Contract requireContract(UUID id) {
        Contract contract = contractRepository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> ApiException.notFound("Contract not found"));
        projectAccess.requireProject(contract.getProjectId());
        return contract;
    }

    private ContractDtos.ContractResponse toResponse(Contract contract) {
        Project project = projectAccess.requireProject(contract.getProjectId());
        return new ContractDtos.ContractResponse(
                contract.getId(), project.getId(), project.getProjectNumber(), project.getName(),
                contract.getContractNumber(), contract.getRevisionNumber(), contract.getSupersedesContractId(),
                contract.getContractType(), contract.getCurrency(),
                MoneyStrings.format(contract.getOriginalValue()), MoneyStrings.format(contract.getRevisedValue()),
                contract.getAwardDate(), contract.getCommencementDate(), contract.getCompletionDate(),
                contract.getStatus().name(), contract.getUpdatedAt(), contract.getVersion());
    }

    private void ensureDates(java.time.LocalDate start, java.time.LocalDate end) {
        if (start != null && end != null && end.isBefore(start)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Completion date cannot be before the commencement date");
        }
    }

    private ContractStatus parseStatus(String status) {
        try {
            return ContractStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Contract status is invalid");
        }
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
