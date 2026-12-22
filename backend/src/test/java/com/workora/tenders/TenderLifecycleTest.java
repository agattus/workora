package com.workora.tenders;

import com.workora.common.exception.ApiException;
import com.workora.tenders.domain.TenderStatus;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenderLifecycleTest {

    @Test
    void allowsForwardAndCorrectionPathsWithoutAutoClosing() {
        TenderLifecycle.assertTransition(TenderStatus.DRAFT, TenderStatus.UNDER_REVIEW, false);
        TenderLifecycle.assertTransition(TenderStatus.UNDER_REVIEW, TenderStatus.READY_TO_SUBMIT, false);
        TenderLifecycle.assertTransition(TenderStatus.READY_TO_SUBMIT, TenderStatus.SUBMITTED, false);
        TenderLifecycle.assertTransition(TenderStatus.SUBMITTED, TenderStatus.AWARDED, false);
        TenderLifecycle.assertTransition(TenderStatus.UNDER_REVIEW, TenderStatus.DRAFT, false);
        assertTrue(TenderLifecycle.allowedTargets(TenderStatus.CANCELLED).isEmpty());
        assertTrue(TenderLifecycle.allowedTargets(TenderStatus.AWARDED).isEmpty());
    }

    @Test
    void rejectsInvalidAndCasualReopen() {
        ApiException skip = assertThrows(ApiException.class,
                () -> TenderLifecycle.assertTransition(TenderStatus.DRAFT, TenderStatus.SUBMITTED, false));
        assertEquals("INVALID_TENDER_STATUS", skip.getCode());
        ApiException closed = assertThrows(ApiException.class,
                () -> TenderLifecycle.assertTransition(TenderStatus.AWARDED, TenderStatus.UNDER_REVIEW, false));
        assertEquals("INVALID_TENDER_STATUS", closed.getCode());
        TenderLifecycle.assertTransition(TenderStatus.NOT_AWARDED, TenderStatus.UNDER_REVIEW, true);
        ApiException badReopen = assertThrows(ApiException.class,
                () -> TenderLifecycle.assertTransition(TenderStatus.SUBMITTED, TenderStatus.UNDER_REVIEW, true));
        assertEquals("INVALID_TENDER_STATUS", badReopen.getCode());
        assertTrue(TenderLifecycle.requiresReason(TenderStatus.CANCELLED, false));
        assertTrue(TenderLifecycle.requiresReason(TenderStatus.UNDER_REVIEW, true));
    }

    @Test
    void everyTerminalTransitionWithoutReopenIsInvalidTenderStatus() {
        for (TenderStatus from : List.of(TenderStatus.AWARDED, TenderStatus.NOT_AWARDED, TenderStatus.CANCELLED)) {
            for (TenderStatus to : TenderStatus.values()) {
                ApiException ex = assertThrows(ApiException.class,
                        () -> TenderLifecycle.assertTransition(from, to, false));
                assertEquals("INVALID_TENDER_STATUS", ex.getCode(), from + " -> " + to + " without reopen");
            }
        }
    }

    @Test
    void reopenIsOnlyAllowedFromTerminalStatusesBackToUnderReview() {
        for (TenderStatus from : List.of(TenderStatus.AWARDED, TenderStatus.NOT_AWARDED, TenderStatus.CANCELLED)) {
            TenderLifecycle.assertTransition(from, TenderStatus.UNDER_REVIEW, true);
            for (TenderStatus to : TenderStatus.values()) {
                if (to == TenderStatus.UNDER_REVIEW) {
                    continue;
                }
                ApiException ex = assertThrows(ApiException.class,
                        () -> TenderLifecycle.assertTransition(from, to, true));
                assertEquals("INVALID_TENDER_STATUS", ex.getCode(), from + " -> " + to + " with reopen");
            }
        }
        for (TenderStatus from : List.of(TenderStatus.DRAFT, TenderStatus.UNDER_REVIEW,
                TenderStatus.READY_TO_SUBMIT, TenderStatus.SUBMITTED)) {
            ApiException ex = assertThrows(ApiException.class,
                    () -> TenderLifecycle.assertTransition(from, TenderStatus.UNDER_REVIEW, true));
            assertEquals("INVALID_TENDER_STATUS", ex.getCode(), from + " -> UNDER_REVIEW with reopen");
        }
    }
}
