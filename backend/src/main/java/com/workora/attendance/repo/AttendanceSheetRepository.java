package com.workora.attendance.repo;

import com.workora.attendance.domain.AttendanceSheet;
import com.workora.attendance.domain.AttendanceSheetStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface AttendanceSheetRepository extends JpaRepository<AttendanceSheet, UUID> {

    Optional<AttendanceSheet> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<AttendanceSheet> findByTenantIdAndSiteIdAndAttendanceDate(UUID tenantId, UUID siteId, LocalDate attendanceDate);

    boolean existsBySiteIdAndAttendanceDate(UUID siteId, LocalDate attendanceDate);

    @Query("""
            select s from AttendanceSheet s
            where s.tenantId = :tenantId
              and (:siteId is null or s.siteId = :siteId)
              and (:status is null or s.status = :status)
              and (:fromDate is null or s.attendanceDate >= :fromDate)
              and (:toDate is null or s.attendanceDate <= :toDate)
              and (
                :seesAll = true
                or s.siteId in (
                  select site.id from com.workora.sites.domain.Site site
                  where site.tenantId = :tenantId
                    and site.projectId in (
                      select m.projectId from com.workora.projects.domain.ProjectMember m
                      where m.tenantId = :tenantId and m.membershipId = :membershipId
                    )
                )
              )
              and (
                :assignedToMe = false
                or s.siteId in (
                  select a.siteId from com.workora.sites.domain.SiteAssignment a
                  where a.tenantId = :tenantId and a.membershipId = :membershipId and a.endsAt is null
                )
              )
              and (
                :projectId is null
                or s.siteId in (
                  select site.id from com.workora.sites.domain.Site site
                  where site.tenantId = :tenantId and site.projectId = :projectId
                )
              )
              and (
                :q = ''
                or s.siteId in (
                  select site.id from com.workora.sites.domain.Site site
                  where site.tenantId = :tenantId
                    and (
                      lower(site.name) like lower(concat('%', :q, '%'))
                      or lower(site.siteCode) like lower(concat('%', :q, '%'))
                      or site.projectId in (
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
    Page<AttendanceSheet> search(
            @Param("tenantId") UUID tenantId,
            @Param("membershipId") UUID membershipId,
            @Param("seesAll") boolean seesAll,
            @Param("siteId") UUID siteId,
            @Param("projectId") UUID projectId,
            @Param("status") AttendanceSheetStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("assignedToMe") boolean assignedToMe,
            @Param("q") String query,
            Pageable pageable
    );
}
