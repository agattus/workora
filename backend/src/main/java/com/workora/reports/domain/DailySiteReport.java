package com.workora.reports.domain;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "daily_site_reports")
public class DailySiteReport {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "site_id", nullable = false)
    private UUID siteId;

    @Column(name = "report_date", nullable = false)
    private LocalDate reportDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private DailySiteReportStatus status;

    @Column(length = 80)
    private String weather;

    @Column(name = "work_done", length = 8000)
    private String workDone;

    @Column(name = "planned_next_day", length = 4000)
    private String plannedNextDay;

    @Column(length = 4000)
    private String issues;

    @Column(name = "safety_notes", length = 4000)
    private String safetyNotes;

    @Column(name = "labour_count")
    private Integer labourCount;

    @Column(name = "staff_count")
    private Integer staffCount;

    @Column(name = "visitor_count")
    private Integer visitorCount;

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

    protected DailySiteReport() {
    }

    public DailySiteReport(UUID id, UUID tenantId, UUID siteId, LocalDate reportDate, UUID createdByMembershipId,
                           Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.siteId = siteId;
        this.reportDate = reportDate;
        this.status = DailySiteReportStatus.DRAFT;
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

    public LocalDate getReportDate() {
        return reportDate;
    }

    public void setReportDate(LocalDate reportDate) {
        this.reportDate = reportDate;
    }

    public DailySiteReportStatus getStatus() {
        return status;
    }

    public String getWeather() {
        return weather;
    }

    public void setWeather(String weather) {
        this.weather = weather;
    }

    public String getWorkDone() {
        return workDone;
    }

    public void setWorkDone(String workDone) {
        this.workDone = workDone;
    }

    public String getPlannedNextDay() {
        return plannedNextDay;
    }

    public void setPlannedNextDay(String plannedNextDay) {
        this.plannedNextDay = plannedNextDay;
    }

    public String getIssues() {
        return issues;
    }

    public void setIssues(String issues) {
        this.issues = issues;
    }

    public String getSafetyNotes() {
        return safetyNotes;
    }

    public void setSafetyNotes(String safetyNotes) {
        this.safetyNotes = safetyNotes;
    }

    public Integer getLabourCount() {
        return labourCount;
    }

    public void setLabourCount(Integer labourCount) {
        this.labourCount = labourCount;
    }

    public Integer getStaffCount() {
        return staffCount;
    }

    public void setStaffCount(Integer staffCount) {
        this.staffCount = staffCount;
    }

    public Integer getVisitorCount() {
        return visitorCount;
    }

    public void setVisitorCount(Integer visitorCount) {
        this.visitorCount = visitorCount;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public UUID getSubmittedByMembershipId() {
        return submittedByMembershipId;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public UUID getReviewedByMembershipId() {
        return reviewedByMembershipId;
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public Instant getLastReturnedAt() {
        return lastReturnedAt;
    }

    public UUID getLastReturnedByMembershipId() {
        return lastReturnedByMembershipId;
    }

    public String getLastReturnNote() {
        return lastReturnNote;
    }

    public List<Map<String, Object>> getReturnHistory() {
        return returnHistory;
    }

    public UUID getCreatedByMembershipId() {
        return createdByMembershipId;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }

    public void submit(UUID membershipId, Instant now) {
        this.status = DailySiteReportStatus.SUBMITTED;
        this.submittedAt = now;
        this.submittedByMembershipId = membershipId;
        this.updatedAt = now;
    }

    public void review(UUID membershipId, String note, Instant now) {
        this.status = DailySiteReportStatus.REVIEWED;
        this.reviewedAt = now;
        this.reviewedByMembershipId = membershipId;
        this.reviewNote = note;
        this.updatedAt = now;
    }

    public void returnForRevision(UUID membershipId, String note, Instant now) {
        this.status = DailySiteReportStatus.RETURNED;
        this.lastReturnedAt = now;
        this.lastReturnedByMembershipId = membershipId;
        this.lastReturnNote = note;
        List<Map<String, Object>> history = new ArrayList<>(this.returnHistory == null ? List.of() : this.returnHistory);
        Map<String, Object> event = new HashMap<>();
        event.put("at", now.toString());
        event.put("membershipId", membershipId.toString());
        event.put("note", note);
        history.add(event);
        this.returnHistory = history;
        this.updatedAt = now;
    }
}
