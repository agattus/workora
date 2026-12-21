package com.workora.sites.domain;

public enum SiteStatus {
    PLANNED,
    ACTIVE,
    ON_HOLD,
    COMPLETED,
    CANCELLED;

    public boolean isClosed() {
        return this == COMPLETED || this == CANCELLED;
    }

    public boolean allowsNewAssignments() {
        return this == PLANNED || this == ACTIVE || this == ON_HOLD;
    }
}
