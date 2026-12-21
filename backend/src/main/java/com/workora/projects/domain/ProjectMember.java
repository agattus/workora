package com.workora.projects.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "project_members")
public class ProjectMember {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "membership_id", nullable = false)
    private UUID membershipId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ProjectAssignment assignment;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ProjectMember() {
    }

    public ProjectMember(UUID id, UUID tenantId, UUID projectId, UUID membershipId, ProjectAssignment assignment,
                         Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.projectId = projectId;
        this.membershipId = membershipId;
        this.assignment = assignment;
        this.createdAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public UUID getMembershipId() {
        return membershipId;
    }

    public ProjectAssignment getAssignment() {
        return assignment;
    }

    public void setAssignment(ProjectAssignment assignment) {
        this.assignment = assignment;
    }
}
