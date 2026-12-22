package com.workora.contracts.repo;

import com.workora.contracts.domain.Contract;
import com.workora.contracts.domain.ContractStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContractRepository extends JpaRepository<Contract, UUID> {

    Optional<Contract> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Contract> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    List<Contract> findByTenantIdAndProjectIdOrderByContractNumberAscRevisionNumberDesc(UUID tenantId, UUID projectId);

    Optional<Contract> findByTenantIdAndProjectIdAndContractNumberAndStatus(
            UUID tenantId, UUID projectId, String contractNumber, ContractStatus status);

    @Query("""
            select coalesce(max(c.revisionNumber), 0) from Contract c
            where c.tenantId = :tenantId and c.projectId = :projectId and c.contractNumber = :contractNumber
            """)
    int maxRevision(@Param("tenantId") UUID tenantId, @Param("projectId") UUID projectId,
                    @Param("contractNumber") String contractNumber);

    @Query("""
            select c from Contract c
            where c.tenantId = :tenantId
              and (:projectId is null or c.projectId = :projectId)
              and (:status is null or c.status = :status)
            """)
    Page<Contract> findForTenant(@Param("tenantId") UUID tenantId, @Param("projectId") UUID projectId,
                                 @Param("status") ContractStatus status, Pageable pageable);

    @Query("""
            select c from Contract c
            where c.tenantId = :tenantId
              and (:projectId is null or c.projectId = :projectId)
              and (:status is null or c.status = :status)
              and c.projectId in (
                select m.projectId from com.workora.projects.domain.ProjectMember m
                where m.tenantId = :tenantId and m.membershipId = :membershipId
              )
            """)
    Page<Contract> findAssigned(@Param("tenantId") UUID tenantId, @Param("membershipId") UUID membershipId,
                                @Param("projectId") UUID projectId, @Param("status") ContractStatus status,
                                Pageable pageable);
}
