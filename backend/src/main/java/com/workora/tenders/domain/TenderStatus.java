package com.workora.tenders.domain;

import java.util.EnumSet;
import java.util.Set;

public enum TenderStatus {
    DRAFT,
    UNDER_REVIEW,
    READY_TO_SUBMIT,
    SUBMITTED,
    AWARDED,
    NOT_AWARDED,
    CANCELLED;

    public boolean allowsFieldEdits() {
        return this == DRAFT || this == UNDER_REVIEW || this == READY_TO_SUBMIT;
    }

    public boolean allowsChecklistAndDocuments() {
        return allowsFieldEdits() || this == SUBMITTED;
    }

    public boolean isTerminal() {
        return this == AWARDED || this == NOT_AWARDED || this == CANCELLED;
    }

    public Set<TenderStatus> permittedTargets() {
        return switch (this) {
            case DRAFT -> EnumSet.of(UNDER_REVIEW, CANCELLED);
            case UNDER_REVIEW -> EnumSet.of(DRAFT, READY_TO_SUBMIT, CANCELLED);
            case READY_TO_SUBMIT -> EnumSet.of(UNDER_REVIEW, SUBMITTED, CANCELLED);
            case SUBMITTED -> EnumSet.of(AWARDED, NOT_AWARDED, CANCELLED);
            case AWARDED, NOT_AWARDED, CANCELLED -> EnumSet.noneOf(TenderStatus.class);
        };
    }
}
