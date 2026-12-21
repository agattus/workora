package com.workora.clients.repo;

import com.workora.clients.domain.Client;
import com.workora.clients.domain.ClientStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface ClientRepository extends JpaRepository<Client, UUID> {

    Optional<Client> findByIdAndTenantId(UUID id, UUID tenantId);

    @Query("""
            select c from Client c
            where c.tenantId = :tenantId
              and (:status is null or c.status = :status)
            """)
    Page<Client> findForTenant(@Param("tenantId") UUID tenantId, @Param("status") ClientStatus status, Pageable pageable);

    @Query("""
            select c from Client c
            where c.tenantId = :tenantId
              and (:status is null or c.status = :status)
              and (
                lower(c.displayName) like lower(concat('%', :q, '%'))
                or lower(coalesce(c.contactName, '')) like lower(concat('%', :q, '%'))
                or lower(coalesce(c.email, '')) like lower(concat('%', :q, '%'))
              )
            """)
    Page<Client> searchForTenant(@Param("tenantId") UUID tenantId, @Param("status") ClientStatus status,
                                 @Param("q") String query, Pageable pageable);

    @Query("""
            select c from Client c
            where c.tenantId = :tenantId
              and (:status is null or c.status = :status)
              and c.id in (
                select p.clientId from com.workora.projects.domain.Project p
                where p.tenantId = :tenantId
                  and p.id in (
                    select m.projectId from com.workora.projects.domain.ProjectMember m
                    where m.tenantId = :tenantId and m.membershipId = :membershipId
                  )
              )
            """)
    Page<Client> findVisible(@Param("tenantId") UUID tenantId, @Param("membershipId") UUID membershipId,
                             @Param("status") ClientStatus status, Pageable pageable);

    @Query("""
            select c from Client c
            where c.tenantId = :tenantId
              and (:status is null or c.status = :status)
              and c.id in :clientIds
              and (
                lower(c.displayName) like lower(concat('%', :q, '%'))
                or lower(coalesce(c.contactName, '')) like lower(concat('%', :q, '%'))
                or lower(coalesce(c.email, '')) like lower(concat('%', :q, '%'))
              )
            """)
    Page<Client> searchVisible(@Param("tenantId") UUID tenantId, @Param("clientIds") Collection<UUID> clientIds,
                               @Param("status") ClientStatus status, @Param("q") String query, Pageable pageable);
}
