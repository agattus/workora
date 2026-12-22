package com.workora.tenders.repo;

import com.workora.tenders.domain.Tender;
import com.workora.tenders.domain.TenderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenderRepository extends JpaRepository<Tender, UUID> {

    Optional<Tender> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tender t where t.id = :id and t.tenantId = :tenantId")
    Optional<Tender> lockByIdAndTenantId(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    List<Tender> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    boolean existsByTenantIdAndTenderReferenceIgnoreCase(UUID tenantId, String tenderReference);

    boolean existsByTenantIdAndIdNotAndTenderReferenceIgnoreCase(UUID tenantId, UUID id, String tenderReference);

    @Query("""
            select t from Tender t
            where t.tenantId = :tenantId
              and (:status is null or t.status = :status)
              and (
                :filterDeadlines = false
                or (
                  t.submissionDeadline >= :deadlineFrom
                  and t.submissionDeadline <= :deadlineTo
                )
              )
              and (
                :q = ''
                or lower(t.title) like lower(concat('%', :q, '%'))
                or lower(coalesce(t.tenderReference, '')) like lower(concat('%', :q, '%'))
                or lower(coalesce(t.issuingOrganization, '')) like lower(concat('%', :q, '%'))
                or lower(coalesce(t.location, '')) like lower(concat('%', :q, '%'))
                or lower(coalesce(t.department, '')) like lower(concat('%', :q, '%'))
              )
            """)
    Page<Tender> search(
            @Param("tenantId") UUID tenantId,
            @Param("status") TenderStatus status,
            @Param("q") String query,
            @Param("filterDeadlines") boolean filterDeadlines,
            @Param("deadlineFrom") LocalDate deadlineFrom,
            @Param("deadlineTo") LocalDate deadlineTo,
            Pageable pageable
    );
}
