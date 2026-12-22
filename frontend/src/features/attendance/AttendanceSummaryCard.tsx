import type { AttendanceHeadcountSummary } from '../../lib/types'
import { formatEffectiveHeadcount } from './attendanceDisplay'

export function AttendanceSummaryCard({
  summary,
  labourCount,
}: {
  summary: AttendanceHeadcountSummary
  labourCount?: number | null
}) {
  return (
    <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-5">
      <SummaryStat label="Present" value={String(summary.presentCount)} />
      <SummaryStat label="Half day" value={String(summary.halfDayCount)} />
      <SummaryStat label="Absent" value={String(summary.absentCount)} />
      <SummaryStat label="Leave" value={String(summary.leaveCount)} />
      <SummaryStat label="Effective headcount" value={formatEffectiveHeadcount(summary.effectiveHeadcount)} />
      {labourCount != null && (
        <p className="sm:col-span-2 lg:col-span-5 text-sm text-slate-600">
          Manual report headcount is {labourCount}. Named attendance is separate and does not replace it.
        </p>
      )}
    </div>
  )
}

function SummaryStat({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg border border-slate-200 px-3 py-2">
      <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{label}</p>
      <p className="mt-1 text-lg font-semibold text-brand-text">{value}</p>
    </div>
  )
}
