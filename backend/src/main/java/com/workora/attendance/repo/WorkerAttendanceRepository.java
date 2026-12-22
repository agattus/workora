package com.workora.attendance.repo;

import com.workora.attendance.domain.WorkerAttendance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkerAttendanceRepository extends JpaRepository<WorkerAttendance, UUID> {

    List<WorkerAttendance> findByTenantIdAndAttendanceSheetIdOrderByCreatedAtAsc(UUID tenantId, UUID attendanceSheetId);

    void deleteByTenantIdAndAttendanceSheetId(UUID tenantId, UUID attendanceSheetId);
}
