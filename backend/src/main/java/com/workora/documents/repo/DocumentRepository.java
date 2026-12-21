package com.workora.documents.repo;

import com.workora.documents.domain.Document;
import com.workora.documents.domain.DocumentEntityType;
import com.workora.documents.domain.DocumentPurgeStatus;
import com.workora.documents.domain.DocumentScanStatus;
import com.workora.documents.domain.DocumentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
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
}
