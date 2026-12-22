package com.workora.projects.repo;

import com.workora.projects.domain.Project;
import com.workora.projects.domain.ProjectStatus;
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

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    Optional<Project> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p.id = :id and p.tenantId = :tenantId")
    Optional<Project> lockByIdAndTenantId(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    List<Project> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    @Query("""
            select distinct p.clientId from Project p
            where p.tenantId = :tenantId
              and p.id in (
                select m.projectId from ProjectMember m
                where m.tenantId = :tenantId and m.membershipId = :membershipId
              )
            """)
    List<UUID> findVisibleClientIds(@Param("tenantId") UUID tenantId, @Param("membershipId") UUID membershipId);

    boolean existsByTenantIdAndProjectNumber(UUID tenantId, String projectNumber);

    boolean existsByTenantIdAndProjectNumberAndIdNot(UUID tenantId, String projectNumber, UUID id);

    @Query("""
            select p from Project p
            where p.tenantId = :tenantId
              and (:status is null or p.status = :status)
              and (:clientId is null or p.clientId = :clientId)
            """)
    Page<Project> findForTenant(@Param("tenantId") UUID tenantId, @Param("status") ProjectStatus status,
                                @Param("clientId") UUID clientId, Pageable pageable);

    @Query("""
            select p from Project p
            where p.tenantId = :tenantId
              and (:status is null or p.status = :status)
              and (:clientId is null or p.clientId = :clientId)
              and (
                lower(p.name) like lower(concat('%', :q, '%'))
                or lower(p.projectNumber) like lower(concat('%', :q, '%'))
                or p.clientId in (
                  select c.id from com.workora.clients.domain.Client c
                  where c.tenantId = :tenantId and lower(c.displayName) like lower(concat('%', :q, '%'))
                )
              )
            """)
    Page<Project> searchForTenant(@Param("tenantId") UUID tenantId, @Param("status") ProjectStatus status,
                                  @Param("clientId") UUID clientId, @Param("q") String query, Pageable pageable);

    @Query("""
            select p from Project p
            where p.tenantId = :tenantId
              and (:status is null or p.status = :status)
              and (:clientId is null or p.clientId = :clientId)
              and p.id in (
                select m.projectId from ProjectMember m
                where m.tenantId = :tenantId and m.membershipId = :membershipId
              )
            """)
    Page<Project> findAssigned(@Param("tenantId") UUID tenantId, @Param("membershipId") UUID membershipId,
                               @Param("status") ProjectStatus status, @Param("clientId") UUID clientId, Pageable pageable);

    @Query("""
            select p from Project p
            where p.tenantId = :tenantId
              and (:status is null or p.status = :status)
              and (:clientId is null or p.clientId = :clientId)
              and p.id in (
                select m.projectId from ProjectMember m
                where m.tenantId = :tenantId and m.membershipId = :membershipId
              )
              and (
                lower(p.name) like lower(concat('%', :q, '%'))
                or lower(p.projectNumber) like lower(concat('%', :q, '%'))
                or p.clientId in (
                  select c.id from com.workora.clients.domain.Client c
                  where c.tenantId = :tenantId and lower(c.displayName) like lower(concat('%', :q, '%'))
                )
              )
            """)
    Page<Project> searchAssigned(@Param("tenantId") UUID tenantId, @Param("membershipId") UUID membershipId,
                                 @Param("status") ProjectStatus status, @Param("clientId") UUID clientId,
                                 @Param("q") String query, Pageable pageable);
}
