package com.workora.tenders;

import com.workora.common.exception.ApiException;
import com.workora.tenders.domain.TenderStatus;

import java.util.List;

public final class TenderLifecycle {

    private TenderLifecycle() {
    }

    public static void assertTransition(TenderStatus from, TenderStatus to, boolean reopen) {
        if (from == null || to == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Tender status is required");
        }
        if (from == to) {
            throw ApiException.conflict("INVALID_TENDER_STATUS",
                    "This tender is already " + label(to));
        }
        if (reopen) {
            if (!from.isTerminal() || to != TenderStatus.UNDER_REVIEW) {
                throw ApiException.conflict("INVALID_TENDER_STATUS",
                        "A closed tender can only be reopened back to under review");
            }
            return;
        }
        if (from.isTerminal()) {
            throw ApiException.conflict("INVALID_TENDER_STATUS",
                    "Awarded, not-awarded, and cancelled tenders can only be reopened with an explicit reopen action");
        }
        if (!from.permittedTargets().contains(to)) {
            throw ApiException.conflict("INVALID_TENDER_STATUS",
                    "Cannot change a " + label(from) + " tender to " + label(to));
        }
    }

    public static boolean requiresReason(TenderStatus to, boolean reopen) {
        return reopen || to == TenderStatus.AWARDED || to == TenderStatus.NOT_AWARDED || to == TenderStatus.CANCELLED;
    }

    public static List<TenderStatus> allowedTargets(TenderStatus from) {
        if (from == null) {
            return List.of();
        }
        return from.permittedTargets().stream().sorted().toList();
    }

    public static String label(TenderStatus status) {
        return switch (status) {
            case DRAFT -> "draft";
            case UNDER_REVIEW -> "under review";
            case READY_TO_SUBMIT -> "ready to submit";
            case SUBMITTED -> "submitted";
            case AWARDED -> "awarded";
            case NOT_AWARDED -> "not awarded";
            case CANCELLED -> "cancelled";
        };
    }
}
