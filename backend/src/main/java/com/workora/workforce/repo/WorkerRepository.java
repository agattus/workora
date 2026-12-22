package com.workora.workforce.repo;

import com.workora.workforce.domain.EmploymentType;
import com.workora.workforce.domain.Worker;
import com.workora.workforce.domain.WorkerStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkerRepository extends JpaRepository<Worker, UUID> {

    Optional<Worker> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Worker> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    boolean existsByTenantIdAndWorkerCodeIgnoreCase(UUID tenantId, String workerCode);

    boolean existsByTenantIdAndIdNotAndWorkerCodeIgnoreCase(UUID tenantId, UUID id, String workerCode);

    boolean existsByTenantIdAndMembershipId(UUID tenantId, UUID membershipId);

    boolean existsByTenantIdAndMembershipIdAndIdNot(UUID tenantId, UUID membershipId, UUID id);

    @Query("""
            select w from Worker w
            where w.tenantId = :tenantId
              and (:status is null or w.status = :status)
              and (:employmentType is null or w.employmentType = :employmentType)
              and (
                :q = ''
                or lower(w.workerCode) like lower(concat('%', :q, '%'))
                or lower(w.fullName) like lower(concat('%', :q, '%'))
                or lower(coalesce(w.phone, '')) like lower(concat('%', :q, '%'))
                or lower(coalesce(w.designation, '')) like lower(concat('%', :q, '%'))
              )
            """)
    Page<Worker> search(
            @Param("tenantId") UUID tenantId,
            @Param("status") WorkerStatus status,
            @Param("employmentType") EmploymentType employmentType,
            @Param("q") String query,
            Pageable pageable
    );
}
