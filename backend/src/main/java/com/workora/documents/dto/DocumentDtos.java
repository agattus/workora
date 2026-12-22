package com.workora.documents.dto;

import com.workora.documents.domain.DocumentCategory;
import com.workora.documents.domain.DocumentEntityType;
import com.workora.documents.domain.DocumentScanStatus;
import com.workora.documents.domain.DocumentStatus;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class DocumentDtos {

    private DocumentDtos() {
    }

    public record DocumentConfig(
            long maxBytes,
            Set<String> allowedExtensions,
            String scanDisclaimer
    ) {
    }

    public record DocumentResponse(
            UUID id,
            String originalFilename,
            String contentType,
            long sizeBytes,
            DocumentCategory category,
            DocumentEntityType entityType,
            UUID entityId,
            String uploadedByName,
            Instant uploadedAt,
            DocumentStatus status,
            DocumentScanStatus scanStatus,
            int versionNumber,
            UUID projectId,
            String projectName,
            String projectNumber,
            String relatedName
    ) {
        public DocumentResponse(
                UUID id,
                String originalFilename,
                String contentType,
                long sizeBytes,
                DocumentCategory category,
                DocumentEntityType entityType,
                UUID entityId,
                String uploadedByName,
                Instant uploadedAt,
                DocumentStatus status,
                DocumentScanStatus scanStatus,
                int versionNumber
        ) {
            this(id, originalFilename, contentType, sizeBytes, category, entityType, entityId, uploadedByName,
                    uploadedAt, status, scanStatus, versionNumber, null, null, null, null);
        }
    }

    public record DocumentDownload(
            String filename,
            String contentType,
            long sizeBytes,
            java.io.InputStream stream
    ) {
    }

    public record UploadFields(
            DocumentEntityType entityType,
            UUID entityId,
            DocumentCategory category
    ) {
    }

    public record MultiFileNote(List<String> unused) {
    }
}
