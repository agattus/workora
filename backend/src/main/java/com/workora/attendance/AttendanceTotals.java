package com.workora.attendance;

import com.workora.attendance.domain.AttendanceStatus;
import com.workora.attendance.domain.WorkerAttendance;
import com.workora.attendance.dto.AttendanceDtos;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

public final class AttendanceTotals {

    public static final String SOURCE = "ATTENDANCE_SHEET";
    private static final BigDecimal HALF = new BigDecimal("0.5");

    private AttendanceTotals() {
    }

    public static AttendanceDtos.AttendanceHeadcountSummary summarize(
            UUID sheetId, String sheetStatus, List<WorkerAttendance> entries) {
        int present = 0;
        int absent = 0;
        int halfDay = 0;
        int leave = 0;
        for (WorkerAttendance entry : entries) {
            AttendanceStatus status = entry.getAttendanceStatus();
            if (status == AttendanceStatus.PRESENT) {
                present++;
            } else if (status == AttendanceStatus.ABSENT) {
                absent++;
            } else if (status == AttendanceStatus.HALF_DAY) {
                halfDay++;
            } else if (status == AttendanceStatus.LEAVE) {
                leave++;
            }
        }
        BigDecimal effective = BigDecimal.valueOf(present)
                .add(BigDecimal.valueOf(halfDay).multiply(HALF))
                .setScale(1, RoundingMode.UNNECESSARY);
        return new AttendanceDtos.AttendanceHeadcountSummary(
                sheetId, sheetStatus, present, absent, halfDay, leave, effective, SOURCE);
    }
}
