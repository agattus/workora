import type { AttendanceSheetStatus, WorkerAttendanceStatus } from '../../lib/types'
import { reportStatusLabel } from '../reports/reportDisplay'

export const attendanceStatuses: WorkerAttendanceStatus[] = ['PRESENT', 'ABSENT', 'HALF_DAY', 'LEAVE']
export const sheetStatuses: AttendanceSheetStatus[] = ['DRAFT', 'SUBMITTED', 'REVIEWED', 'RETURNED']

export function sheetStatusLabel(status: AttendanceSheetStatus): string {
  return reportStatusLabel(status)
}

export function attendanceStatusLabel(status: WorkerAttendanceStatus): string {
  if (status === 'PRESENT') return 'Present'
  if (status === 'ABSENT') return 'Absent'
  if (status === 'HALF_DAY') return 'Half day'
  return 'Leave'
}

export function formatEffectiveHeadcount(value: number | string): string {
  const numeric = typeof value === 'number' ? value : Number(value)
  if (!Number.isFinite(numeric)) return String(value)
  return numeric.toFixed(1)
}
