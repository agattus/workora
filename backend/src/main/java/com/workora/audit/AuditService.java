package com.workora.audit;

import com.workora.tenant.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final Clock clock;

    public AuditService(AuditLogRepository auditLogRepository, Clock clock) {
        this.auditLogRepository = auditLogRepository;
        this.clock = clock;
    }

    @Transactional
    public void record(String action, String resourceType, UUID resourceId, Map<String, Object> details) {
        UUID tenantId = null;
        UUID actorId = null;
        try {
            TenantContext.Snapshot snapshot = TenantContext.require();
            tenantId = snapshot.tenantId();
            actorId = snapshot.userId();
        } catch (Exception ignored) {
            // Unauthenticated flows such as login failure still write an audit row.
        }
        record(tenantId, actorId, action, resourceType, resourceId, details);
    }

    @Transactional
    public void record(UUID tenantId, UUID actorUserId, String action, String resourceType, UUID resourceId,
                       Map<String, Object> details) {
        auditLogRepository.save(new AuditLog(
                UUID.randomUUID(),
                tenantId,
                actorUserId,
                action,
                resourceType,
                resourceId,
                details,
                currentIp(),
                clock.instant()
        ));
    }

    private String currentIp() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return null;
        }
        HttpServletRequest request = attributes.getRequest();
        return request.getRemoteAddr();
    }
}
