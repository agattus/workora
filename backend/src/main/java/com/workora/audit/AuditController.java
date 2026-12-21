package com.workora.audit;

import com.workora.common.api.ApiResponse;
import com.workora.common.api.PageMeta;
import com.workora.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/audit-logs")
public class AuditController {

    private final AuditLogRepository auditLogRepository;

    public AuditController(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('audit:read')")
    public ApiResponse<List<AuditLogResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Page<AuditLog> result = auditLogRepository.findByTenantId(
                TenantContext.requireTenantId(),
                PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        List<AuditLogResponse> data = result.getContent().stream()
                .map(log -> new AuditLogResponse(
                        log.getId(),
                        log.getActorUserId(),
                        log.getAction(),
                        log.getResourceType(),
                        log.getResourceId(),
                        log.getDetails(),
                        log.getCreatedAt()
                ))
                .toList();
        return ApiResponse.ok(data, new PageMeta(result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages()));
    }
}
