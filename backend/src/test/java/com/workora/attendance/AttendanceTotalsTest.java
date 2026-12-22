package com.workora.attendance;

import com.workora.attendance.domain.AttendanceStatus;
import com.workora.attendance.domain.WorkerAttendance;
import com.workora.attendance.dto.AttendanceDtos;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AttendanceTotalsTest {

    @Test
    void effectiveHeadcountCountsPresentPlusHalfDays() {
        UUID sheetId = UUID.randomUUID();
        List<WorkerAttendance> entries = List.of(
                entry(AttendanceStatus.PRESENT),
                entry(AttendanceStatus.PRESENT),
                entry(AttendanceStatus.HALF_DAY),
                entry(AttendanceStatus.ABSENT),
                entry(AttendanceStatus.LEAVE)
        );

        AttendanceDtos.AttendanceHeadcountSummary summary = AttendanceTotals.summarize(sheetId, "DRAFT", entries);

        assertEquals(sheetId, summary.attendanceSheetId());
        assertEquals("DRAFT", summary.attendanceStatus());
        assertEquals(2, summary.presentCount());
        assertEquals(1, summary.absentCount());
        assertEquals(1, summary.halfDayCount());
        assertEquals(1, summary.leaveCount());
        assertEquals(new BigDecimal("2.5"), summary.effectiveHeadcount());
        assertEquals("ATTENDANCE_SHEET", summary.source());
    }

    @Test
    void emptySheetHasZeroEffectiveHeadcount() {
        AttendanceDtos.AttendanceHeadcountSummary summary = AttendanceTotals.summarize(
                UUID.randomUUID(), "DRAFT", List.of());
        assertEquals(0, summary.presentCount());
        assertEquals(new BigDecimal("0.0"), summary.effectiveHeadcount());
    }

    private WorkerAttendance entry(AttendanceStatus status) {
        Instant now = Instant.parse("2026-12-21T12:00:00Z");
        return new WorkerAttendance(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                status, null, now);
    }
}
