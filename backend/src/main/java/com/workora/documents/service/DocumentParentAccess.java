package com.workora.documents.service;

import com.workora.common.exception.ApiException;
import com.workora.contracts.domain.Contract;
import com.workora.contracts.repo.ContractRepository;
import com.workora.documents.domain.DocumentEntityType;
import com.workora.projects.service.ProjectAccess;
import com.workora.tenant.TenantContext;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

@Component
public class DocumentParentAccess {

    private static final Set<DocumentEntityType> IMPLEMENTED = EnumSet.of(
            DocumentEntityType.PROJECT, DocumentEntityType.CONTRACT);

    private final ProjectAccess projectAccess;
    private final ContractRepository contractRepository;

    public DocumentParentAccess(ProjectAccess projectAccess, ContractRepository contractRepository) {
        this.projectAccess = projectAccess;
        this.contractRepository = contractRepository;
    }

    public void requireAccessible(DocumentEntityType entityType, UUID entityId) {
        if (entityType == null || entityId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Choose the record this document belongs to");
        }
        if (!IMPLEMENTED.contains(entityType)) {
            throw ApiException.badRequest("ENTITY_TYPE_UNAVAILABLE", "Documents cannot be attached to that record yet");
        }
        if (entityType == DocumentEntityType.PROJECT) {
            projectAccess.requireProject(entityId);
            return;
        }
        Contract contract = contractRepository.findByIdAndTenantId(entityId, TenantContext.requireTenantId())
                .orElseThrow(() -> ApiException.notFound("Document not found"));
        projectAccess.requireProject(contract.getProjectId());
    }
}
