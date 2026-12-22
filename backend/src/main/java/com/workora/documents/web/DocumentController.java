package com.workora.documents.web;

import com.workora.common.api.ApiResponse;
import com.workora.documents.dto.DocumentDtos;
import com.workora.documents.service.DocumentService;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @GetMapping("/config")
    @PreAuthorize("hasAuthority('documents:read')")
    public ApiResponse<DocumentDtos.DocumentConfig> config() {
        return ApiResponse.ok(documentService.config());
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('documents:write') or hasAuthority('reports:submit')")
    public ApiResponse<DocumentDtos.DocumentResponse> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam String entityType,
            @RequestParam UUID entityId,
            @RequestParam(required = false) String category
    ) {
        return ApiResponse.ok(documentService.upload(file, entityType, entityId, category));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('documents:read')")
    public ApiResponse<List<DocumentDtos.DocumentResponse>> list(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) UUID entityId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate uploadedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate uploadedTo,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int bounded = Math.min(size, 100);
        Page<DocumentDtos.DocumentResponse> result = entityId != null
                ? documentService.list(page, bounded, entityType, entityId)
                : documentService.listLibrary(page, bounded, q, entityType, projectId, uploadedFrom, uploadedTo, sort);
        return ApiResponse.ok(result.getContent(), documentService.meta(result));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('documents:read')")
    public ApiResponse<DocumentDtos.DocumentResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(documentService.get(id));
    }

    @GetMapping("/{id}/download")
    @PreAuthorize("hasAuthority('documents:read')")
    public ResponseEntity<InputStreamResource> download(@PathVariable UUID id) {
        DocumentDtos.DocumentDownload file = documentService.download(id);
        boolean inline = file.contentType().startsWith("image/") || "application/pdf".equals(file.contentType());
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.filename(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .contentLength(file.sizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new InputStreamResource(file.stream()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('documents:write') or hasAuthority('reports:submit')")
    public ApiResponse<Void> delete(@PathVariable UUID id) {
        documentService.delete(id);
        return ApiResponse.ok(null);
    }
}
