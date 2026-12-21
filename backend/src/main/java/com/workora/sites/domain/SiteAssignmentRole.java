package com.workora.sites.domain;

import com.workora.projects.domain.ProjectAssignment;

public enum SiteAssignmentRole {
    SUPERVISOR,
    MEMBER,
    VIEWER;

    public ProjectAssignment projectAssignment() {
        return switch (this) {
            case SUPERVISOR -> ProjectAssignment.SUPERVISOR;
            case MEMBER -> ProjectAssignment.MEMBER;
            case VIEWER -> ProjectAssignment.VIEWER;
        };
    }
}
