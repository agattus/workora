package com.workora.sites.repo;

import com.workora.sites.domain.Site;
import com.workora.sites.domain.SiteStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SiteRepository extends JpaRepository<Site, UUID> {

    Optional<Site> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Site> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Site s where s.id = :id and s.tenantId = :tenantId")
    Optional<Site> lockByIdAndTenantId(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    boolean existsByProjectIdAndIdNotAndSiteCodeIgnoreCase(UUID projectId, UUID siteId, String siteCode);

    boolean existsByProjectIdAndSiteCodeIgnoreCase(UUID projectId, String siteCode);

    @Query("""
            select s.id from Site s
            where s.tenantId = :tenantId and s.projectId = :projectId
            order by s.id
            """)
    List<UUID> findIdsByTenantIdAndProjectIdOrderById(
            @Param("tenantId") UUID tenantId, @Param("projectId") UUID projectId);

    @Query("""
            select s from Site s
            where s.tenantId = :tenantId
              and (:projectId is null or s.projectId = :projectId)
              and (:status is null or s.status = :status)
              and (
                :seesAll = true
                or s.projectId in (
                  select m.projectId from com.workora.projects.domain.ProjectMember m
                  where m.tenantId = :tenantId and m.membershipId = :membershipId
                )
              )
              and (
                :assignedToMe = false
                or s.id in (
                  select a.siteId from com.workora.sites.domain.SiteAssignment a
                  where a.tenantId = :tenantId and a.membershipId = :membershipId and a.endsAt is null
                )
              )
              and (
                :q = ''
                or lower(s.name) like lower(concat('%', :q, '%'))
                or lower(s.siteCode) like lower(concat('%', :q, '%'))
                or lower(coalesce(s.locationLabel, '')) like lower(concat('%', :q, '%'))
                or s.projectId in (
                  select p.id from com.workora.projects.domain.Project p
                  where p.tenantId = :tenantId
                    and (
                      lower(p.name) like lower(concat('%', :q, '%'))
                      or lower(p.projectNumber) like lower(concat('%', :q, '%'))
                    )
                )
              )
            """)
    Page<Site> search(
            @Param("tenantId") UUID tenantId,
            @Param("membershipId") UUID membershipId,
            @Param("seesAll") boolean seesAll,
            @Param("projectId") UUID projectId,
            @Param("status") SiteStatus status,
            @Param("assignedToMe") boolean assignedToMe,
            @Param("q") String query,
            Pageable pageable
    );
}
