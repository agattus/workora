package com.workora.workforce.service;

import com.workora.audit.AuditService;
import com.workora.common.api.PageMeta;
import com.workora.common.exception.ApiException;
import com.workora.identity.domain.Membership;
import com.workora.identity.repo.MembershipRepository;
import com.workora.tenant.TenantContext;
import com.workora.workforce.domain.EmploymentType;
import com.workora.workforce.domain.Worker;
import com.workora.workforce.domain.WorkerStatus;
import com.workora.workforce.dto.PatchValue;
import com.workora.workforce.dto.WorkerDtos;
import com.workora.workforce.repo.WorkerRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class WorkerService {

    private static final Pattern EMAIL = Pattern.compile("^[^@]+@[^@]+\\.[^@]+$");
    private static final Pattern PHONE = Pattern.compile("^[+0-9().\\s-]{6,50}$");

    private final WorkerRepository workerRepository;
    private final MembershipRepository membershipRepository;
    private final AuditService auditService;
    private final Clock clock;

    public WorkerService(WorkerRepository workerRepository, MembershipRepository membershipRepository,
                         AuditService auditService, Clock clock) {
        this.workerRepository = workerRepository;
        this.membershipRepository = membershipRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<WorkerDtos.WorkerResponse> list(int page, int size, String query, String status, String employmentType) {
        UUID tenantId = TenantContext.requireTenantId();
        WorkerStatus parsedStatus = blank(status) ? null : parseStatus(status);
        EmploymentType parsedType = blank(employmentType) ? null : parseEmploymentType(employmentType);
        String q = query == null ? "" : query.trim();
        PageRequest pageable = PageRequest.of(page, size, Sort.by("fullName").ascending().and(Sort.by("id")));
        return workerRepository.search(tenantId, parsedStatus, parsedType, q, pageable).map(this::toResponse);
    }

    public PageMeta meta(Page<?> page) {
        return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public WorkerDtos.WorkerResponse get(UUID id) {
        return toResponse(requireWorker(id));
    }

    @Transactional
    public WorkerDtos.WorkerResponse create(WorkerDtos.SaveWorkerRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        Instant now = clock.instant();
        String code = requireCode(request.workerCode());
        ensureUniqueCode(tenantId, code, null);
        Worker worker = new Worker(
                UUID.randomUUID(),
                tenantId,
                code,
                requireName(request.fullName()),
                parseEmploymentType(request.employmentType()),
                TenantContext.require().membershipId(),
                now);
        apply(worker, request, now, true);
        persist(worker);
        auditService.record("WORKER_CREATED", "worker", worker.getId(), details(worker));
        if (worker.getMembershipId() != null) {
            auditService.record("WORKER_MEMBERSHIP_LINKED", "worker", worker.getId(), details(worker));
        }
        return toResponse(worker);
    }

    @Transactional
    public WorkerDtos.WorkerResponse update(UUID id, WorkerDtos.PatchWorkerRequest request) {
        Worker worker = requireWorker(id);
        if (request.version() == null || request.version() != worker.getVersion()) {
            throw ApiException.conflict("STALE_VERSION", "This worker was changed by someone else. Reload and try again.");
        }
        WorkerStatus previousStatus = worker.getStatus();
        UUID previousMembership = worker.getMembershipId();
        applyPatch(worker, request, clock.instant());
        persist(worker);
        auditService.record("WORKER_UPDATED", "worker", worker.getId(), details(worker));
        if (previousStatus != worker.getStatus()) {
            String action = worker.getStatus() == WorkerStatus.INACTIVE ? "WORKER_DEACTIVATED" : "WORKER_ACTIVATED";
            auditService.record(action, "worker", worker.getId(), details(worker));
        }
        if (!java.util.Objects.equals(previousMembership, worker.getMembershipId())) {
            if (previousMembership != null) {
                auditService.record("WORKER_MEMBERSHIP_UNLINKED", "worker", worker.getId(), details(worker));
            }
            if (worker.getMembershipId() != null) {
                auditService.record("WORKER_MEMBERSHIP_LINKED", "worker", worker.getId(), details(worker));
            }
        }
        return toResponse(worker);
    }

    private Worker requireWorker(UUID id) {
        return workerRepository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> ApiException.notFound("Worker not found"));
    }

    private void apply(Worker worker, WorkerDtos.SaveWorkerRequest request, Instant now, boolean creating) {
        worker.setEmploymentType(parseEmploymentType(request.employmentType()));
        worker.setPhone(normalizePhone(request.phone()));
        worker.setEmail(normalizeEmail(request.email()));
        worker.setDesignation(blankToNull(request.designation()));
        worker.setJoiningDate(request.joiningDate());
        worker.setNotes(blankToNull(request.notes()));
        if (!creating || !blank(request.status())) {
            worker.setStatus(parseStatus(blank(request.status()) ? "ACTIVE" : request.status()));
        }
        worker.setMembershipId(resolveMembership(worker, request.membershipId()));
        worker.touch(now);
    }

    private void applyPatch(Worker worker, WorkerDtos.PatchWorkerRequest request, Instant now) {
        if (request.workerCode() != null) {
            String code = requireCode(request.workerCode());
            ensureUniqueCode(worker.getTenantId(), code, worker.getId());
            worker.setWorkerCode(code);
        }
        if (request.fullName() != null) {
            worker.setFullName(requireName(request.fullName()));
        }
        if (request.employmentType() != null) {
            worker.setEmploymentType(parseEmploymentType(request.employmentType()));
        }
        applyStringPatch(request.phone(), worker::setPhone, this::normalizePhone);
        applyStringPatch(request.email(), worker::setEmail, this::normalizeEmail);
        applyStringPatch(request.designation(), worker::setDesignation, this::blankToNull);
        if (request.joiningDate() != null && request.joiningDate().isPresent()) {
            worker.setJoiningDate(request.joiningDate().value());
        }
        applyStringPatch(request.notes(), worker::setNotes, this::blankToNull);
        if (request.status() != null && request.status().isPresent()) {
            if (blank(request.status().value())) {
                throw ApiException.badRequest("VALIDATION_ERROR", "Worker status is invalid");
            }
            worker.setStatus(parseStatus(request.status().value()));
        }
        if (request.membershipId() != null && request.membershipId().isPresent()) {
            worker.setMembershipId(resolveMembership(worker, request.membershipId().value()));
        }
        worker.touch(now);
    }

    private void applyStringPatch(PatchValue<String> field, java.util.function.Consumer<String> setter,
                                  java.util.function.UnaryOperator<String> normalize) {
        if (field != null && field.isPresent()) {
            setter.accept(normalize.apply(field.value()));
        }
    }

    private UUID resolveMembership(Worker worker, UUID membershipId) {
        if (membershipId == null) {
            return null;
        }
        UUID tenantId = worker.getTenantId();
        membershipRepository.findByIdAndTenantId(membershipId, tenantId)
                .orElseThrow(() -> ApiException.notFound("Member not found"));
        boolean taken = worker.getId() == null
                ? workerRepository.existsByTenantIdAndMembershipId(tenantId, membershipId)
                : workerRepository.existsByTenantIdAndMembershipIdAndIdNot(tenantId, membershipId, worker.getId());
        if (taken) {
            throw ApiException.conflict("MEMBERSHIP_LINKED", "That login is already linked to another worker");
        }
        return membershipId;
    }

    private void persist(Worker worker) {
        try {
            workerRepository.saveAndFlush(worker);
        } catch (DataIntegrityViolationException ex) {
            String message = String.valueOf(ex.getMostSpecificCause().getMessage());
            if (message.contains("uq_workers_tenant_code_ci")) {
                throw duplicateCode();
            }
            if (message.contains("uq_workers_tenant_membership")) {
                throw ApiException.conflict("MEMBERSHIP_LINKED", "That login is already linked to another worker");
            }
            throw ex;
        }
    }

    private void ensureUniqueCode(UUID tenantId, String code, UUID excludeId) {
        boolean duplicate = excludeId == null
                ? workerRepository.existsByTenantIdAndWorkerCodeIgnoreCase(tenantId, code)
                : workerRepository.existsByTenantIdAndIdNotAndWorkerCodeIgnoreCase(tenantId, excludeId, code);
        if (duplicate) {
            throw duplicateCode();
        }
    }

    private WorkerDtos.WorkerResponse toResponse(Worker worker) {
        String membershipName = null;
        String membershipEmail = null;
        if (worker.getMembershipId() != null) {
            Membership membership = membershipRepository.findWithUserAndRole(worker.getMembershipId())
                    .filter(item -> item.getTenantId().equals(worker.getTenantId()))
                    .orElse(null);
            if (membership != null) {
                membershipName = membership.getUser().getFullName();
                membershipEmail = membership.getUser().getEmail();
            }
        }
        return new WorkerDtos.WorkerResponse(
                worker.getId(),
                worker.getWorkerCode(),
                worker.getFullName(),
                worker.getPhone(),
                worker.getEmail(),
                worker.getDesignation(),
                worker.getEmploymentType().name(),
                worker.getStatus().name(),
                worker.getJoiningDate(),
                worker.getMembershipId(),
                membershipName,
                membershipEmail,
                worker.getNotes(),
                worker.getUpdatedAt(),
                worker.getVersion()
        );
    }

    private Map<String, Object> details(Worker worker) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("workerId", worker.getId().toString());
        details.put("workerCode", worker.getWorkerCode());
        details.put("status", worker.getStatus().name());
        details.put("employmentType", worker.getEmploymentType().name());
        if (worker.getMembershipId() != null) {
            details.put("membershipId", worker.getMembershipId().toString());
        }
        return details;
    }

    private String requireCode(String value) {
        String code = value == null ? "" : value.trim();
        if (code.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Worker code is required");
        }
        return code;
    }

    private String requireName(String value) {
        String name = value == null ? "" : value.trim();
        if (name.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Worker name is required");
        }
        return name;
    }

    private String normalizePhone(String value) {
        String phone = blankToNull(value);
        if (phone == null) {
            return null;
        }
        if (!PHONE.matcher(phone).matches()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Enter a valid phone number");
        }
        return phone;
    }

    private String normalizeEmail(String value) {
        String email = blankToNull(value);
        if (email == null) {
            return null;
        }
        if (!EMAIL.matcher(email).matches()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Enter a valid email address");
        }
        return email;
    }

    private EmploymentType parseEmploymentType(String value) {
        if (blank(value)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Worker type is required");
        }
        try {
            return EmploymentType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Worker type is invalid");
        }
    }

    private WorkerStatus parseStatus(String status) {
        try {
            return WorkerStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Worker status is invalid");
        }
    }

    private ApiException duplicateCode() {
        return ApiException.conflict("DUPLICATE_WORKER_CODE", "A worker with this code already exists");
    }

    private String blankToNull(String value) {
        return blank(value) ? null : value.trim();
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
