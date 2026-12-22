package com.workora.reports.repo;

import com.workora.reports.domain.DailySiteReport;
import com.workora.reports.domain.DailySiteReportStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DailySiteReportRepository extends JpaRepository<DailySiteReport, UUID> {

    Optional<DailySiteReport> findByIdAndTenantId(UUID id, UUID tenantId);

    List<DailySiteReport> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    boolean existsBySiteIdAndReportDate(UUID siteId, LocalDate reportDate);

    boolean existsBySiteIdAndReportDateAndIdNot(UUID siteId, LocalDate reportDate, UUID id);

    @Query("""
            select r from DailySiteReport r
            where r.tenantId = :tenantId
              and (:siteId is null or r.siteId = :siteId)
              and (:status is null or r.status = :status)
              and (:fromDate is null or r.reportDate >= :fromDate)
              and (:toDate is null or r.reportDate <= :toDate)
              and (
                :seesAll = true
                or r.siteId in (
                  select s.id from com.workora.sites.domain.Site s
                  where s.tenantId = :tenantId
                    and s.projectId in (
                      select m.projectId from com.workora.projects.domain.ProjectMember m
                      where m.tenantId = :tenantId and m.membershipId = :membershipId
                    )
                )
              )
              and (
                :assignedToMe = false
                or r.siteId in (
                  select a.siteId from com.workora.sites.domain.SiteAssignment a
                  where a.tenantId = :tenantId and a.membershipId = :membershipId and a.endsAt is null
                )
              )
              and (
                :projectId is null
                or r.siteId in (
                  select s.id from com.workora.sites.domain.Site s
                  where s.tenantId = :tenantId and s.projectId = :projectId
                )
              )
              and (
                :q = ''
                or r.siteId in (
                  select s.id from com.workora.sites.domain.Site s
                  where s.tenantId = :tenantId
                    and (
                      lower(s.name) like lower(concat('%', :q, '%'))
                      or lower(s.siteCode) like lower(concat('%', :q, '%'))
                      or s.projectId in (
                        select p.id from com.workora.projects.domain.Project p
                        where p.tenantId = :tenantId
                          and (
                            lower(p.name) like lower(concat('%', :q, '%'))
                            or lower(p.projectNumber) like lower(concat('%', :q, '%'))
                          )
                      )
                    )
                )
              )
            """)
    Page<DailySiteReport> search(
            @Param("tenantId") UUID tenantId,
            @Param("membershipId") UUID membershipId,
            @Param("seesAll") boolean seesAll,
            @Param("siteId") UUID siteId,
            @Param("projectId") UUID projectId,
            @Param("status") DailySiteReportStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("assignedToMe") boolean assignedToMe,
            @Param("q") String query,
            Pageable pageable
    );
}
