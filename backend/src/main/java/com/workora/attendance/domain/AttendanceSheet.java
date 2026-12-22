package com.workora.attendance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "attendance_sheets")
public class AttendanceSheet {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "site_id", nullable = false)
    private UUID siteId;

    @Column(name = "attendance_date", nullable = false)
    private LocalDate attendanceDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AttendanceSheetStatus status;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "submitted_by_membership_id")
    private UUID submittedByMembershipId;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "reviewed_by_membership_id")
    private UUID reviewedByMembershipId;

    @Column(name = "review_note", length = 2000)
    private String reviewNote;

    @Column(name = "last_returned_at")
    private Instant lastReturnedAt;

    @Column(name = "last_returned_by_membership_id")
    private UUID lastReturnedByMembershipId;

    @Column(name = "last_return_note", length = 2000)
    private String lastReturnNote;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "return_history", nullable = false, columnDefinition = "jsonb")
    private List<Map<String, Object>> returnHistory = new ArrayList<>();

    @Column(name = "created_by_membership_id", nullable = false)
    private UUID createdByMembershipId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected AttendanceSheet() {
    }

    public AttendanceSheet(UUID id, UUID tenantId, UUID siteId, LocalDate attendanceDate,
                           UUID createdByMembershipId, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.siteId = siteId;
        this.attendanceDate = attendanceDate;
        this.status = AttendanceSheetStatus.DRAFT;
        this.returnHistory = new ArrayList<>();
        this.createdByMembershipId = createdByMembershipId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getSiteId() {
        return siteId;
    }

    public LocalDate getAttendanceDate() {
        return attendanceDate;
    }

    public AttendanceSheetStatus getStatus() {
        return status;
    }

    public void setStatus(AttendanceSheetStatus status) {
        this.status = status;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(Instant submittedAt) {
        this.submittedAt = submittedAt;
    }

    public UUID getSubmittedByMembershipId() {
        return submittedByMembershipId;
    }

    public void setSubmittedByMembershipId(UUID submittedByMembershipId) {
        this.submittedByMembershipId = submittedByMembershipId;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(Instant reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public UUID getReviewedByMembershipId() {
        return reviewedByMembershipId;
    }

    public void setReviewedByMembershipId(UUID reviewedByMembershipId) {
        this.reviewedByMembershipId = reviewedByMembershipId;
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public void setReviewNote(String reviewNote) {
        this.reviewNote = reviewNote;
    }

    public Instant getLastReturnedAt() {
        return lastReturnedAt;
    }

    public void setLastReturnedAt(Instant lastReturnedAt) {
        this.lastReturnedAt = lastReturnedAt;
    }

    public UUID getLastReturnedByMembershipId() {
        return lastReturnedByMembershipId;
    }

    public void setLastReturnedByMembershipId(UUID lastReturnedByMembershipId) {
        this.lastReturnedByMembershipId = lastReturnedByMembershipId;
    }

    public String getLastReturnNote() {
        return lastReturnNote;
    }

    public void setLastReturnNote(String lastReturnNote) {
        this.lastReturnNote = lastReturnNote;
    }

    public List<Map<String, Object>> getReturnHistory() {
        return returnHistory;
    }

    public void setReturnHistory(List<Map<String, Object>> returnHistory) {
        this.returnHistory = returnHistory;
    }

    public UUID getCreatedByMembershipId() {
        return createdByMembershipId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public long getVersion() {
        return version;
    }
}
