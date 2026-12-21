package com.workora.reports.domain;

public enum DailySiteReportStatus {
    DRAFT,
    SUBMITTED,
    REVIEWED,
    RETURNED;

    public boolean allowsEdits() {
        return this == DRAFT || this == RETURNED;
    }

    public boolean allowsAttachments() {
        return allowsEdits();
    }

    public boolean canSubmit() {
        return this == DRAFT || this == RETURNED;
    }

    public boolean canReview() {
        return this == SUBMITTED;
    }
}
