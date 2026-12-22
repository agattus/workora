import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetch, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { AttendanceSheetRecord, Company, SiteRecord } from '../../lib/types'
import { formatShortDate } from '../operations/contractDates'
import { ErrorText, Notice } from '../operations/fields'
import { isoDateInTimeZone } from '../reports/reportDate'
import { sheetStatusLabel } from './attendanceDisplay'

export function SiteAttendanceCard({ site }: { site: SiteRecord }) {
  const { hasPermission } = useAuth()
  const canRead = hasPermission('attendance:read')
  const canSubmit = hasPermission('attendance:submit')
  const canReadCompany = hasPermission('company:read')
  const toast = useToast()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const company = useQuery({
    queryKey: ['company'],
    queryFn: () => apiFetch<Company>('/company'),
    enabled: canSubmit && canReadCompany,
  })
  const sheets = useQuery({
    queryKey: ['site-attendance', site.id],
    queryFn: () => apiFetchPage<AttendanceSheetRecord[]>(`/sites/${site.id}/attendance?page=0&size=5`),
    enabled: canRead,
  })
  const today = isoDateInTimeZone(company.data?.timezone)
  const existingToday = sheets.data?.data.find((item) => item.attendanceDate === today)
  const siteOpen = site.status === 'PLANNED' || site.status === 'ACTIVE' || site.status === 'ON_HOLD'
  const create = useMutation({
    mutationFn: () => apiFetch<AttendanceSheetRecord>(`/sites/${site.id}/attendance`, {
      method: 'POST',
      body: JSON.stringify({ attendanceDate: today, entries: [] }),
    }),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['attendance'] })
      queryClient.invalidateQueries({ queryKey: ['site-attendance', site.id] })
      navigate(`/app/attendance/${created.id}`)
    },
    onError: (reason: Error) => toast.push(reason.message, 'error'),
  })

  if (!canRead) return null

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="font-medium">Attendance</h2>
          <p className="text-sm text-slate-600">One named sheet per date. Workers do not need a login.</p>
        </div>
        {canSubmit && siteOpen && (
          existingToday ? (
            <Button variant="secondary" className="min-h-11" onClick={() => navigate(`/app/attendance/${existingToday.id}`)}>
              Open today’s attendance
            </Button>
          ) : (
            <Button className="min-h-11" disabled={create.isPending} onClick={() => create.mutate()}>
              {create.isPending ? 'Creating…' : 'Add today’s attendance'}
            </Button>
          )
        )}
      </div>
      {sheets.isLoading && <Notice>Loading attendance…</Notice>}
      {sheets.isError && (
        <ErrorText>{sheets.error instanceof ApiClientError ? sheets.error.message : 'Unable to load attendance'}</ErrorText>
      )}
      {!sheets.isError && sheets.data?.data.length === 0 && <Notice>No attendance sheets yet.</Notice>}
      <ul className="space-y-2">
        {sheets.data?.data.map((sheet) => (
          <li key={sheet.id}>
            <Link to={`/app/attendance/${sheet.id}`} className="block rounded-lg border border-slate-200 px-3 py-2 text-sm hover:bg-slate-50">
              {formatShortDate(sheet.attendanceDate)} · {sheetStatusLabel(sheet.status)}
            </Link>
          </li>
        ))}
      </ul>
      {(sheets.data?.meta?.totalElements ?? 0) > 5 && (
        <Link className="text-sm text-brand-blue" to="/app/attendance">View all attendance</Link>
      )}
    </div>
  )
}
