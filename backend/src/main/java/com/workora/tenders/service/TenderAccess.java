package com.workora.tenders.service;

import com.workora.common.exception.ApiException;
import com.workora.tenant.TenantContext;
import com.workora.tenders.domain.Tender;
import com.workora.tenders.repo.TenderRepository;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class TenderAccess {

    private final TenderRepository tenderRepository;
    private final TenderRowLockGate tenderRowLockGate;

    public TenderAccess(TenderRepository tenderRepository, TenderRowLockGate tenderRowLockGate) {
        this.tenderRepository = tenderRepository;
        this.tenderRowLockGate = tenderRowLockGate;
    }

    public Tender requireTender(UUID tenderId) {
        if (tenderId == null) {
            throw ApiException.notFound("Tender not found");
        }
        return tenderRepository.findByIdAndTenantId(tenderId, TenantContext.requireTenantId())
                .orElseThrow(() -> ApiException.notFound("Tender not found"));
    }

    public Tender requireLockedTender(UUID tenderId) {
        if (tenderId == null) {
            throw ApiException.notFound("Tender not found");
        }
        Tender tender = tenderRepository.lockByIdAndTenantId(tenderId, TenantContext.requireTenantId())
                .orElseThrow(() -> ApiException.notFound("Tender not found"));
        tenderRowLockGate.afterAcquired(tender.getId());
        return tender;
    }

    public void requireRead() {
        if (!TenantContext.require().hasPermission("tenders:read")) {
            throw ApiException.forbidden("TENDER_READ_NOT_ALLOWED", "You do not have permission to view tenders");
        }
    }

    public void requireWrite() {
        if (!TenantContext.require().hasPermission("tenders:write")) {
            throw ApiException.forbidden("TENDER_WRITE_NOT_ALLOWED", "You do not have permission to change tenders");
        }
    }

    public void requireManageStatus() {
        if (!TenantContext.require().hasPermission("tenders:manage_status")) {
            throw ApiException.forbidden("TENDER_STATUS_NOT_ALLOWED",
                    "You do not have permission to change tender status");
        }
    }
}
