package com.workora.tenders.service;

import com.workora.audit.AuditService;
import com.workora.common.api.PageMeta;
import com.workora.common.exception.ApiException;
import com.workora.common.money.MoneyStrings;
import com.workora.company.domain.Company;
import com.workora.company.repo.CompanyRepository;
import com.workora.documents.domain.Document;
import com.workora.documents.domain.DocumentEntityType;
import com.workora.documents.repo.DocumentRepository;
import com.workora.identity.domain.Membership;
import com.workora.identity.repo.MembershipRepository;
import com.workora.tenant.TenantContext;
import com.workora.tenders.TenderLifecycle;
import com.workora.tenders.domain.Tender;
import com.workora.tenders.domain.TenderRequirement;
import com.workora.tenders.domain.TenderRequirementCategory;
import com.workora.tenders.domain.TenderRequirementStatus;
import com.workora.tenders.domain.TenderStatus;
import com.workora.tenders.domain.TenderStatusHistory;
import com.workora.tenders.domain.TenderType;
import com.workora.tenders.dto.TenderDtos;
import com.workora.tenders.repo.TenderRepository;
import com.workora.tenders.repo.TenderRequirementRepository;
import com.workora.tenders.repo.TenderStatusHistoryRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TenderService {

    private final TenderRepository tenderRepository;
    private final TenderRequirementRepository requirementRepository;
    private final TenderStatusHistoryRepository historyRepository;
    private final TenderAccess tenderAccess;
    private final CompanyRepository companyRepository;
    private final DocumentRepository documentRepository;
    private final MembershipRepository membershipRepository;
    private final AuditService auditService;
    private final Clock clock;

    public TenderService(
            TenderRepository tenderRepository,
            TenderRequirementRepository requirementRepository,
            TenderStatusHistoryRepository historyRepository,
            TenderAccess tenderAccess,
            CompanyRepository companyRepository,
            DocumentRepository documentRepository,
            MembershipRepository membershipRepository,
            AuditService auditService,
            Clock clock
    ) {
        this.tenderRepository = tenderRepository;
        this.requirementRepository = requirementRepository;
        this.historyRepository = historyRepository;
        this.tenderAccess = tenderAccess;
        this.companyRepository = companyRepository;
        this.documentRepository = documentRepository;
        this.membershipRepository = membershipRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<TenderDtos.TenderListItem> list(int page, int size, String query, String status,
                                                LocalDate deadlineFrom, LocalDate deadlineTo) {
        tenderAccess.requireRead();
        if (deadlineFrom != null && deadlineTo != null && deadlineFrom.isAfter(deadlineTo)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Choose a deadline range that starts before it ends");
        }
        TenderStatus parsedStatus = blank(status) ? null : parseStatus(status);
        String q = query == null ? "" : query.trim();
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Order.asc("submissionDeadline").nullsLast())
                .and(Sort.by(Sort.Order.desc("updatedAt"))).and(Sort.by("id")));
        boolean filterDeadlines = deadlineFrom != null || deadlineTo != null;
        LocalDate from = deadlineFrom == null ? LocalDate.EPOCH : deadlineFrom;
        LocalDate to = deadlineTo == null ? LocalDate.of(9999, 12, 31) : deadlineTo;
        return tenderRepository.search(
                        TenantContext.requireTenantId(), parsedStatus, q, filterDeadlines, from, to, pageable)
                .map(this::toListItem);
    }

    public PageMeta meta(Page<?> page) {
        return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public TenderDtos.TenderResponse get(UUID id) {
        tenderAccess.requireRead();
        return toResponse(tenderAccess.requireTender(id));
    }

    @Transactional
    public TenderDtos.TenderResponse create(TenderDtos.SaveTenderRequest request) {
        tenderAccess.requireWrite();
        TenantContext.Snapshot snapshot = TenantContext.require();
        Instant now = clock.instant();
        String title = requireTitle(request.title());
        TenderType type = parseType(blank(request.tenderType()) ? "OPEN" : request.tenderType());
        String currency = resolveCurrency(request.currency());
        String reference = blankToNull(request.tenderReference());
        ensureUniqueReference(snapshot.tenantId(), reference, null);
        Tender tender = new Tender(UUID.randomUUID(), snapshot.tenantId(), title, type, currency, snapshot.membershipId(), now);
        apply(tender, request, false);
        persist(tender);
        recordHistory(tender, null, TenderStatus.DRAFT, false, "Tender registered", snapshot.membershipId(), now);
        auditService.record("TENDER_CREATED", "tender", tender.getId(), details(tender));
        return toResponse(tender);
    }

    @Transactional
    public TenderDtos.TenderResponse update(UUID id, TenderDtos.SaveTenderRequest request) {
        tenderAccess.requireWrite();
        Tender tender = tenderAccess.requireLockedTender(id);
        ensureVersion(tender, request.version());
        if (!tender.getStatus().allowsFieldEdits()) {
            throw ApiException.conflict("TENDER_NOT_EDITABLE",
                    "Submitted, awarded, not-awarded, and cancelled tenders cannot be edited");
        }
        String reference = blankToNull(request.tenderReference());
        ensureUniqueReference(tender.getTenantId(), reference, tender.getId());
        apply(tender, request, true);
        persist(tender);
        auditService.record("TENDER_UPDATED", "tender", tender.getId(), details(tender));
        return toResponse(tender);
    }

    @Transactional
    public TenderDtos.TenderResponse changeStatus(UUID id, TenderDtos.ChangeStatusRequest request) {
        tenderAccess.requireManageStatus();
        Tender tender = tenderAccess.requireLockedTender(id);
        ensureVersion(tender, request.version());
        TenderStatus from = tender.getStatus();
        TenderStatus to = parseStatus(request.status());
        boolean reopen = request.reopen();
        TenderLifecycle.assertTransition(from, to, reopen);
        String reason = blankToNull(request.reason());
        if (TenderLifecycle.requiresReason(to, reopen) && reason == null) {
            throw ApiException.badRequest("VALIDATION_ERROR",
                    reopen ? "A reason is required to reopen a closed tender" : "A reason is required for this status change");
        }
        TenantContext.Snapshot snapshot = TenantContext.require();
        Instant now = clock.instant();
        tender.setStatus(to);
        tender.touch(snapshot.membershipId(), now);
        persist(tender);
        recordHistory(tender, from, to, reopen, reason, snapshot.membershipId(), now);
        String action = reopen ? "TENDER_REOPENED" : "TENDER_STATUS_CHANGED";
        Map<String, Object> details = details(tender);
        details.put("fromStatus", from.name());
        details.put("toStatus", to.name());
        details.put("reopen", reopen);
        if (reason != null) {
            details.put("reason", reason);
        }
        auditService.record(action, "tender", tender.getId(), details);
        return toResponse(tender);
    }

    @Transactional(readOnly = true)
    public List<TenderDtos.StatusHistoryItem> history(UUID tenderId) {
        tenderAccess.requireRead();
        Tender tender = tenderAccess.requireTender(tenderId);
        return historyRepository.findByTenantIdAndTenderIdOrderByCreatedAtAsc(tender.getTenantId(), tender.getId())
                .stream()
                .map(this::toHistoryItem)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TenderDtos.RequirementResponse> listRequirements(UUID tenderId) {
        tenderAccess.requireRead();
        Tender tender = tenderAccess.requireTender(tenderId);
        return requirementRepository.findByTenantIdAndTenderIdOrderByCreatedAtAsc(tender.getTenantId(), tender.getId())
                .stream()
                .map(this::toRequirement)
                .toList();
    }

    @Transactional
    public TenderDtos.RequirementResponse createRequirement(UUID tenderId, TenderDtos.SaveRequirementRequest request) {
        tenderAccess.requireWrite();
        Tender tender = tenderAccess.requireLockedTender(tenderId);
        ensureChecklistEditable(tender);
        Instant now = clock.instant();
        TenderRequirement requirement = new TenderRequirement(
                UUID.randomUUID(),
                tender.getTenantId(),
                tender.getId(),
                requireRequirementTitle(request.title()),
                parseRequirementCategory(request.category()),
                now);
        applyRequirement(tender, requirement, request, true);
        requirementRepository.saveAndFlush(requirement);
        auditService.record("TENDER_REQUIREMENT_CREATED", "tender", tender.getId(), requirementDetails(requirement));
        return toRequirement(requirement);
    }

    @Transactional
    public TenderDtos.RequirementResponse updateRequirement(UUID tenderId, UUID requirementId,
                                                            TenderDtos.SaveRequirementRequest request) {
        tenderAccess.requireWrite();
        Tender tender = tenderAccess.requireLockedTender(tenderId);
        ensureChecklistEditable(tender);
        TenderRequirement requirement = requireRequirement(tender, requirementId);
        if (request.version() == null || request.version() != requirement.getVersion()) {
            throw ApiException.conflict("STALE_VERSION", "This requirement was changed by someone else. Reload and try again.");
        }
        applyRequirement(tender, requirement, request, false);
        requirement.touch(clock.instant());
        requirementRepository.saveAndFlush(requirement);
        auditService.record("TENDER_REQUIREMENT_UPDATED", "tender", tender.getId(), requirementDetails(requirement));
        return toRequirement(requirement);
    }

    @Transactional
    public void deleteRequirement(UUID tenderId, UUID requirementId) {
        tenderAccess.requireWrite();
        Tender tender = tenderAccess.requireLockedTender(tenderId);
        ensureChecklistEditable(tender);
        TenderRequirement requirement = requireRequirement(tender, requirementId);
        requirementRepository.delete(requirement);
        auditService.record("TENDER_REQUIREMENT_DELETED", "tender", tender.getId(), requirementDetails(requirement));
    }

    private void apply(Tender tender, TenderDtos.SaveTenderRequest request, boolean updating) {
        tender.setTitle(requireTitle(request.title()));
        tender.setTenderReference(blankToNull(request.tenderReference()));
        tender.setDescription(blankToNull(request.description()));
        tender.setIssuingOrganization(blankToNull(request.issuingOrganization()));
        tender.setDepartment(blankToNull(request.department()));
        tender.setLocation(blankToNull(request.location()));
        tender.setIndustry(blankToNull(request.industry()));
        tender.setTenderType(parseType(blank(request.tenderType()) ? tender.getTenderType().name() : request.tenderType()));
        tender.setEstimatedValue(MoneyStrings.parseOptional(request.estimatedValue(), "Estimated value"));
        tender.setCurrency(resolveCurrency(blank(request.currency()) ? tender.getCurrency() : request.currency()));
        tender.setEmdAmount(MoneyStrings.parseOptional(request.emdAmount(), "EMD amount"));
        tender.setTenderFee(MoneyStrings.parseOptional(request.tenderFee(), "Tender fee"));
        tender.setPublicationDate(request.publicationDate());
        tender.setDocumentDownloadDeadline(request.documentDownloadDeadline());
        tender.setClarificationDeadline(request.clarificationDeadline());
        tender.setSubmissionDeadline(request.submissionDeadline());
        tender.setOpeningDate(request.openingDate());
        tender.setExpectedCompletionPeriod(blankToNull(request.expectedCompletionPeriod()));
        tender.setInternalNotes(blankToNull(request.internalNotes()));
        if (request.industryDetails() != null || !updating) {
            tender.setIndustryDetails(sanitizeDetails(request.industryDetails()));
        }
        ensureDateOrder(tender);
        tender.touch(TenantContext.require().membershipId(), clock.instant());
    }

    private void applyRequirement(Tender tender, TenderRequirement requirement,
                                  TenderDtos.SaveRequirementRequest request, boolean creating) {
        if (!creating || request.title() != null) {
            requirement.setTitle(requireRequirementTitle(request.title()));
        }
        requirement.setDescription(blankToNull(request.description()));
        if (!blank(request.category())) {
            requirement.setCategory(parseRequirementCategory(request.category()));
        }
        if (request.mandatory() != null) {
            requirement.setMandatory(request.mandatory());
        }
        if (!blank(request.status())) {
            requirement.setStatus(parseRequirementStatus(request.status()));
        }
        requirement.setNotes(blankToNull(request.notes()));
        requirement.setSupportingDocumentId(resolveSupportingDocument(tender, request.supportingDocumentId()));
    }

    private UUID resolveSupportingDocument(Tender tender, UUID documentId) {
        if (documentId == null) {
            return null;
        }
        Document document = documentRepository.findByIdAndTenantId(documentId, tender.getTenantId())
                .orElseThrow(() -> ApiException.notFound("Document not found"));
        if (document.getEntityType() != DocumentEntityType.TENDER
                || !document.getEntityId().equals(tender.getId())
                || !document.isDownloadable()) {
            throw ApiException.badRequest("VALIDATION_ERROR",
                    "Supporting documents must be an active file attached to this tender");
        }
        return document.getId();
    }

    private void ensureChecklistEditable(Tender tender) {
        if (!tender.getStatus().allowsChecklistAndDocuments()) {
            throw ApiException.conflict("TENDER_NOT_EDITABLE",
                    "Eligibility items cannot be changed after this tender is awarded, not awarded, or cancelled");
        }
    }

    private TenderRequirement requireRequirement(Tender tender, UUID requirementId) {
        return requirementRepository.findByIdAndTenantIdAndTenderId(requirementId, tender.getTenantId(), tender.getId())
                .orElseThrow(() -> ApiException.notFound("Requirement not found"));
    }

    private void persist(Tender tender) {
        try {
            tenderRepository.saveAndFlush(tender);
        } catch (DataIntegrityViolationException ex) {
            String message = String.valueOf(ex.getMostSpecificCause().getMessage());
            if (message.contains("uq_tenders_tenant_reference_ci")) {
                throw duplicateReference();
            }
            throw ex;
        }
    }

    private void ensureUniqueReference(UUID tenantId, String reference, UUID excludeId) {
        if (reference == null) {
            return;
        }
        boolean duplicate = excludeId == null
                ? tenderRepository.existsByTenantIdAndTenderReferenceIgnoreCase(tenantId, reference)
                : tenderRepository.existsByTenantIdAndIdNotAndTenderReferenceIgnoreCase(tenantId, excludeId, reference);
        if (duplicate) {
            throw duplicateReference();
        }
    }

    private void recordHistory(Tender tender, TenderStatus from, TenderStatus to, boolean reopen, String reason,
                               UUID actorMembershipId, Instant now) {
        historyRepository.save(new TenderStatusHistory(
                UUID.randomUUID(),
                tender.getTenantId(),
                tender.getId(),
                from,
                to,
                reopen,
                reason,
                actorMembershipId,
                now
        ));
    }

    private void ensureVersion(Tender tender, Long version) {
        if (version == null || version != tender.getVersion()) {
            throw ApiException.conflict("STALE_VERSION",
                    "This tender was changed by someone else. Reload and try again.");
        }
    }

    private void ensureDateOrder(Tender tender) {
        LocalDate publication = tender.getPublicationDate();
        ensureNotAfter(publication, tender.getDocumentDownloadDeadline(), "Document download deadline cannot be before publication date");
        ensureNotAfter(publication, tender.getClarificationDeadline(), "Clarification deadline cannot be before publication date");
        ensureNotAfter(publication, tender.getSubmissionDeadline(), "Submission deadline cannot be before publication date");
        ensureNotAfter(tender.getDocumentDownloadDeadline(), tender.getSubmissionDeadline(),
                "Submission deadline cannot be before the document download deadline");
        ensureNotAfter(tender.getClarificationDeadline(), tender.getSubmissionDeadline(),
                "Submission deadline cannot be before the clarification deadline");
        ensureNotAfter(publication, tender.getOpeningDate(),
                "Opening date cannot be before publication date");
        ensureNotAfter(tender.getSubmissionDeadline(), tender.getOpeningDate(),
                "Opening date cannot be before the submission deadline");
    }

    private void ensureNotAfter(LocalDate start, LocalDate end, String message) {
        if (start != null && end != null && end.isBefore(start)) {
            throw ApiException.badRequest("VALIDATION_ERROR", message);
        }
    }

    private TenderDtos.TenderListItem toListItem(Tender tender) {
        return new TenderDtos.TenderListItem(
                tender.getId(),
                tender.getTenderReference(),
                tender.getTitle(),
                tender.getIssuingOrganization(),
                tender.getLocation(),
                tender.getIndustry(),
                tender.getTenderType().name(),
                tender.getCurrency(),
                MoneyStrings.formatOptional(tender.getEstimatedValue()),
                tender.getSubmissionDeadline(),
                tender.getStatus().name(),
                tender.getUpdatedAt(),
                tender.getVersion()
        );
    }

    private TenderDtos.TenderResponse toResponse(Tender tender) {
        return new TenderDtos.TenderResponse(
                tender.getId(),
                tender.getTenderReference(),
                tender.getTitle(),
                tender.getDescription(),
                tender.getIssuingOrganization(),
                tender.getDepartment(),
                tender.getLocation(),
                tender.getIndustry(),
                tender.getTenderType().name(),
                tender.getCurrency(),
                MoneyStrings.formatOptional(tender.getEstimatedValue()),
                MoneyStrings.formatOptional(tender.getEmdAmount()),
                MoneyStrings.formatOptional(tender.getTenderFee()),
                tender.getPublicationDate(),
                tender.getDocumentDownloadDeadline(),
                tender.getClarificationDeadline(),
                tender.getSubmissionDeadline(),
                tender.getOpeningDate(),
                tender.getExpectedCompletionPeriod(),
                tender.getStatus().name(),
                tender.getInternalNotes(),
                tender.getIndustryDetails() == null ? Map.of() : tender.getIndustryDetails(),
                TenderLifecycle.allowedTargets(tender.getStatus()).stream().map(Enum::name).toList(),
                tender.getStatus().isTerminal(),
                tender.getStatus().allowsFieldEdits(),
                tender.getStatus().allowsChecklistAndDocuments(),
                tender.getCreatedByMembershipId(),
                membershipName(tender.getCreatedByMembershipId()),
                tender.getUpdatedByMembershipId(),
                membershipName(tender.getUpdatedByMembershipId()),
                tender.getCreatedAt(),
                tender.getUpdatedAt(),
                tender.getVersion()
        );
    }

    private TenderDtos.StatusHistoryItem toHistoryItem(TenderStatusHistory row) {
        return new TenderDtos.StatusHistoryItem(
                row.getId(),
                row.getFromStatus() == null ? null : row.getFromStatus().name(),
                row.getToStatus().name(),
                row.isReopen(),
                row.getReason(),
                row.getActorMembershipId(),
                membershipName(row.getActorMembershipId()),
                row.getCreatedAt()
        );
    }

    private TenderDtos.RequirementResponse toRequirement(TenderRequirement requirement) {
        String documentName = null;
        if (requirement.getSupportingDocumentId() != null) {
            documentName = documentRepository.findByIdAndTenantId(
                            requirement.getSupportingDocumentId(), requirement.getTenantId())
                    .filter(Document::isDownloadable)
                    .map(Document::getOriginalFilename)
                    .orElse(null);
        }
        return new TenderDtos.RequirementResponse(
                requirement.getId(),
                requirement.getTenderId(),
                requirement.getTitle(),
                requirement.getDescription(),
                requirement.getCategory().name(),
                requirement.isMandatory(),
                requirement.getStatus().name(),
                requirement.getNotes(),
                requirement.getSupportingDocumentId(),
                documentName,
                requirement.getUpdatedAt(),
                requirement.getVersion()
        );
    }

    private String membershipName(UUID membershipId) {
        if (membershipId == null) {
            return "Unknown";
        }
        return membershipRepository.findWithUserAndRole(membershipId)
                .map(Membership::getUser)
                .map(user -> user.getFullName())
                .orElse("Unknown");
    }

    private Map<String, Object> details(Tender tender) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("tenderId", tender.getId().toString());
        details.put("title", tender.getTitle());
        details.put("status", tender.getStatus().name());
        if (tender.getTenderReference() != null) {
            details.put("tenderReference", tender.getTenderReference());
        }
        return details;
    }

    private Map<String, Object> requirementDetails(TenderRequirement requirement) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("requirementId", requirement.getId().toString());
        details.put("title", requirement.getTitle());
        details.put("status", requirement.getStatus().name());
        details.put("category", requirement.getCategory().name());
        return details;
    }

    private Map<String, Object> sanitizeDetails(Map<String, Object> details) {
        if (details == null || details.isEmpty()) {
            return new HashMap<>();
        }
        if (details.size() > 20) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Too many additional tender details");
        }
        Map<String, Object> cleaned = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : details.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().trim();
            if (key.isBlank() || key.length() > 80) {
                throw ApiException.badRequest("VALIDATION_ERROR", "Additional detail names must be 1–80 characters");
            }
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }
            String text = String.valueOf(value).trim();
            if (text.isBlank()) {
                continue;
            }
            if (text.length() > 500) {
                throw ApiException.badRequest("VALIDATION_ERROR", "Additional detail values must be 500 characters or fewer");
            }
            cleaned.put(key, text);
        }
        return cleaned;
    }

    private String resolveCurrency(String value) {
        if (!blank(value)) {
            return MoneyStrings.currency(value);
        }
        return companyRepository.findByTenantId(TenantContext.requireTenantId())
                .map(Company::getCurrency)
                .orElse("INR");
    }

    private String requireTitle(String value) {
        String title = value == null ? "" : value.trim();
        if (title.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Tender title is required");
        }
        return title;
    }

    private String requireRequirementTitle(String value) {
        String title = value == null ? "" : value.trim();
        if (title.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Requirement title is required");
        }
        return title;
    }

    private TenderStatus parseStatus(String value) {
        try {
            return TenderStatus.valueOf(value.trim().toUpperCase());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Tender status is invalid");
        }
    }

    private TenderType parseType(String value) {
        try {
            return TenderType.valueOf(value.trim().toUpperCase());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Tender type is invalid");
        }
    }

    private TenderRequirementCategory parseRequirementCategory(String value) {
        try {
            return TenderRequirementCategory.valueOf(value.trim().toUpperCase());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Requirement category is invalid");
        }
    }

    private TenderRequirementStatus parseRequirementStatus(String value) {
        try {
            return TenderRequirementStatus.valueOf(value.trim().toUpperCase());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Requirement status is invalid");
        }
    }

    private ApiException duplicateReference() {
        return ApiException.conflict("DUPLICATE_TENDER_REFERENCE", "A tender with this reference already exists");
    }

    private String blankToNull(String value) {
        return blank(value) ? null : value.trim();
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
