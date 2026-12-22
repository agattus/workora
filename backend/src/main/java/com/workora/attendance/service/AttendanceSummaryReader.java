package com.workora.attendance.service;

import com.workora.attendance.AttendanceTotals;
import com.workora.attendance.domain.AttendanceSheet;
import com.workora.attendance.domain.WorkerAttendance;
import com.workora.attendance.dto.AttendanceDtos;
import com.workora.attendance.repo.AttendanceSheetRepository;
import com.workora.attendance.repo.WorkerAttendanceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class AttendanceSummaryReader {

    private final AttendanceSheetRepository sheetRepository;
    private final WorkerAttendanceRepository entryRepository;

    public AttendanceSummaryReader(AttendanceSheetRepository sheetRepository,
                                   WorkerAttendanceRepository entryRepository) {
        this.sheetRepository = sheetRepository;
        this.entryRepository = entryRepository;
    }

    @Transactional(readOnly = true)
    public Optional<AttendanceDtos.AttendanceHeadcountSummary> summaryFor(UUID tenantId, UUID siteId, LocalDate date) {
        Optional<AttendanceSheet> sheet = sheetRepository.findByTenantIdAndSiteIdAndAttendanceDate(tenantId, siteId, date);
        if (sheet.isEmpty()) {
            return Optional.empty();
        }
        AttendanceSheet found = sheet.get();
        List<WorkerAttendance> entries = entryRepository.findByTenantIdAndAttendanceSheetIdOrderByCreatedAtAsc(
                tenantId, found.getId());
        return Optional.of(AttendanceTotals.summarize(found.getId(), found.getStatus().name(), entries));
    }
}
