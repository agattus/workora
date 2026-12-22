package com.workora.sites.repo;

import com.workora.sites.domain.SiteAssignment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SiteAssignmentRepository extends JpaRepository<SiteAssignment, UUID> {

    List<SiteAssignment> findByTenantIdAndSiteIdOrderByStartsAtDesc(UUID tenantId, UUID siteId);

    List<SiteAssignment> findByTenantIdAndSiteIdAndEndsAtIsNullOrderByStartsAtDesc(UUID tenantId, UUID siteId);

    Optional<SiteAssignment> findByIdAndTenantIdAndSiteId(UUID id, UUID tenantId, UUID siteId);

    boolean existsByTenantIdAndSiteIdAndMembershipIdAndEndsAtIsNull(UUID tenantId, UUID siteId, UUID membershipId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select a from SiteAssignment a
            where a.tenantId = :tenantId and a.siteId = :siteId
              and a.membershipId = :membershipId and a.endsAt is null
            """)
    Optional<SiteAssignment> lockCurrent(
            @Param("tenantId") UUID tenantId,
            @Param("siteId") UUID siteId,
            @Param("membershipId") UUID membershipId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select a from SiteAssignment a
            where a.tenantId = :tenantId and a.siteId = :siteId and a.endsAt is null
            """)
    List<SiteAssignment> lockCurrentForSite(@Param("tenantId") UUID tenantId, @Param("siteId") UUID siteId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select a from SiteAssignment a
            where a.tenantId = :tenantId
              and a.membershipId = :membershipId
              and a.endsAt is null
              and a.siteId in :siteIds
            order by a.siteId, a.id
            """)
    List<SiteAssignment> lockCurrentForMembershipOnSites(
            @Param("tenantId") UUID tenantId,
            @Param("membershipId") UUID membershipId,
            @Param("siteIds") Collection<UUID> siteIds
    );
}
