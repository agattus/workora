package com.workora.attendance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "worker_attendance")
public class WorkerAttendance {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "attendance_sheet_id", nullable = false)
    private UUID attendanceSheetId;

    @Column(name = "worker_id", nullable = false)
    private UUID workerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "attendance_status", nullable = false, length = 32)
    private AttendanceStatus attendanceStatus;

    @Column(length = 500)
    private String remarks;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WorkerAttendance() {
    }

    public WorkerAttendance(UUID id, UUID tenantId, UUID attendanceSheetId, UUID workerId,
                            AttendanceStatus attendanceStatus, String remarks, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.attendanceSheetId = attendanceSheetId;
        this.workerId = workerId;
        this.attendanceStatus = attendanceStatus;
        this.remarks = remarks;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getAttendanceSheetId() {
        return attendanceSheetId;
    }

    public UUID getWorkerId() {
        return workerId;
    }

    public AttendanceStatus getAttendanceStatus() {
        return attendanceStatus;
    }

    public String getRemarks() {
        return remarks;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
