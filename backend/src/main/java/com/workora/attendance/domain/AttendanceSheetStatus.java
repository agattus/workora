package com.workora.attendance.domain;

public enum AttendanceSheetStatus {
    DRAFT,
    SUBMITTED,
    REVIEWED,
    RETURNED;

    public boolean allowsEdits() {
        return this == DRAFT || this == RETURNED;
    }

    public boolean canSubmit() {
        return this == DRAFT || this == RETURNED;
    }

    public boolean canReview() {
        return this == SUBMITTED;
    }
}
