package com.workora.documents.repo;

import com.workora.documents.domain.Document;
import com.workora.documents.domain.DocumentEntityType;
import com.workora.documents.domain.DocumentPurgeStatus;
import com.workora.documents.domain.DocumentScanStatus;
import com.workora.documents.domain.DocumentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    Optional<Document> findByIdAndTenantId(UUID id, UUID tenantId);

    Page<Document> findByTenantIdAndEntityTypeAndEntityIdAndStatusAndScanStatusNot(
            UUID tenantId, DocumentEntityType entityType, UUID entityId, DocumentStatus status,
            DocumentScanStatus scanStatus, Pageable pageable);

    List<Document> findByStatusAndUpdatedAtBefore(DocumentStatus status, Instant cutoff);

    List<Document> findByPurgeStatus(DocumentPurgeStatus purgeStatus);

    @Query("""
            select d from Document d
            where d.tenantId = :tenantId
              and d.status = com.workora.documents.domain.DocumentStatus.ACTIVE
              and d.scanStatus <> com.workora.documents.domain.DocumentScanStatus.QUARANTINED
              and d.entityType in :types
              and (
                :q = ''
                or lower(d.originalFilename) like lower(concat('%', :q, '%'))
              )
              and d.createdAt >= :uploadedFrom
              and d.createdAt < :uploadedTo
              and (
                (
                  d.entityType = com.workora.documents.domain.DocumentEntityType.PROJECT
                  and d.entityId in (
                    select p.id from com.workora.projects.domain.Project p
                    where p.tenantId = :tenantId
                      and (:projectId is null or p.id = :projectId)
                      and (
                        :seesAll = true
                        or p.id in (
                          select m.projectId from com.workora.projects.domain.ProjectMember m
                          where m.tenantId = :tenantId and m.membershipId = :membershipId
                        )
                      )
                  )
                )
                or (
                  d.entityType = com.workora.documents.domain.DocumentEntityType.CONTRACT
                  and d.entityId in (
                    select c.id from com.workora.contracts.domain.Contract c
                    where c.tenantId = :tenantId
                      and (:projectId is null or c.projectId = :projectId)
                      and (
                        :seesAll = true
                        or c.projectId in (
                          select m.projectId from com.workora.projects.domain.ProjectMember m
                          where m.tenantId = :tenantId and m.membershipId = :membershipId
                        )
                      )
                  )
                )
                or (
                  d.entityType = com.workora.documents.domain.DocumentEntityType.SITE
                  and d.entityId in (
                    select s.id from com.workora.sites.domain.Site s
                    where s.tenantId = :tenantId
                      and (:projectId is null or s.projectId = :projectId)
                      and (
                        :seesAll = true
                        or s.projectId in (
                          select m.projectId from com.workora.projects.domain.ProjectMember m
                          where m.tenantId = :tenantId and m.membershipId = :membershipId
                        )
                      )
                  )
                )
                or (
                  d.entityType = com.workora.documents.domain.DocumentEntityType.SITE_REPORT
                  and d.entityId in (
                    select r.id from com.workora.reports.domain.DailySiteReport r
                    where r.tenantId = :tenantId
                      and r.siteId in (
                        select s.id from com.workora.sites.domain.Site s
                        where s.tenantId = :tenantId
                          and (:projectId is null or s.projectId = :projectId)
                          and (
                            :seesAll = true
                            or s.projectId in (
                              select m.projectId from com.workora.projects.domain.ProjectMember m
                              where m.tenantId = :tenantId and m.membershipId = :membershipId
                            )
                          )
                      )
                  )
                )
                or (
                  d.entityType = com.workora.documents.domain.DocumentEntityType.TENDER
                  and :projectId is null
                  and :canReadTenders = true
                  and d.entityId in (
                    select t.id from com.workora.tenders.domain.Tender t
                    where t.tenantId = :tenantId
                  )
                )
              )
            """)
    Page<Document> searchLibrary(
            @Param("tenantId") UUID tenantId,
            @Param("membershipId") UUID membershipId,
            @Param("seesAll") boolean seesAll,
            @Param("canReadTenders") boolean canReadTenders,
            @Param("types") Collection<DocumentEntityType> types,
            @Param("projectId") UUID projectId,
            @Param("q") String query,
            @Param("uploadedFrom") Instant uploadedFrom,
            @Param("uploadedTo") Instant uploadedTo,
            Pageable pageable
    );
}
