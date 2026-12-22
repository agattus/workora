package com.workora.tenders.repo;

import com.workora.tenders.domain.TenderRequirement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenderRequirementRepository extends JpaRepository<TenderRequirement, UUID> {

    List<TenderRequirement> findByTenantIdAndTenderIdOrderByCreatedAtAsc(UUID tenantId, UUID tenderId);

    Optional<TenderRequirement> findByIdAndTenantIdAndTenderId(UUID id, UUID tenantId, UUID tenderId);

    boolean existsByTenantIdAndSupportingDocumentId(UUID tenantId, UUID supportingDocumentId);
}
