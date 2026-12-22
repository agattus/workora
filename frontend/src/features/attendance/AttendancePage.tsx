import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { Input } from '../../components/ui/input'
import { ApiClientError, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { AttendanceSheetRecord, AttendanceSheetStatus } from '../../lib/types'
import { formatShortDate } from '../operations/contractDates'
import { ErrorText, Notice } from '../operations/fields'
import { formatEffectiveHeadcount, sheetStatusLabel, sheetStatuses } from './attendanceDisplay'

export function AttendancePage() {
  const { user } = useAuth()
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [page, setPage] = useState(0)
  const assignedToMe = user?.role === 'SITE_SUPERVISOR'
  const sheets = useQuery({
    queryKey: ['attendance', search, status, from, to, page, assignedToMe],
    queryFn: () => {
      const params = new URLSearchParams({ page: String(page), size: '20' })
      if (search.trim()) params.set('q', search.trim())
      if (status) params.set('status', status)
      if (from) params.set('from', from)
      if (to) params.set('to', to)
      if (assignedToMe) params.set('assignedToMe', 'true')
      return apiFetchPage<AttendanceSheetRecord[]>(`/attendance?${params}`)
    },
  })
  const meta = sheets.data?.meta
  const totalPages = meta?.totalPages ?? 0

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-brand-text">Attendance</h1>
        <p className="mt-1 text-sm text-slate-600">
          {assignedToMe
            ? 'Named worker attendance for sites you are currently assigned to. Workers do not need a Workora login.'
            : 'Named worker attendance on projects you can access. Workers do not need a Workora login.'}
        </p>
      </div>
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Input value={search} onChange={(event) => { setSearch(event.target.value); setPage(0) }} placeholder="Search site or project" aria-label="Search attendance" className="min-h-11" />
        <select className="min-h-11 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={status} onChange={(event) => { setStatus(event.target.value); setPage(0) }} aria-label="Filter attendance status">
          <option value="">All statuses</option>
          {sheetStatuses.map((item) => <option key={item} value={item}>{sheetStatusLabel(item as AttendanceSheetStatus)}</option>)}
        </select>
        <Input type="date" value={from} onChange={(event) => { setFrom(event.target.value); setPage(0) }} aria-label="From date" className="min-h-11" />
        <Input type="date" value={to} onChange={(event) => { setTo(event.target.value); setPage(0) }} aria-label="To date" className="min-h-11" />
      </div>
      {sheets.isLoading && <Notice>Loading attendance…</Notice>}
      {sheets.isError && (
        <ErrorText>{sheets.error instanceof ApiClientError ? sheets.error.message : 'Unable to load attendance.'}</ErrorText>
      )}
      {!sheets.isError && sheets.data?.data.length === 0 && (
        <Notice>{assignedToMe ? 'No attendance on your assigned sites yet.' : 'No attendance sheets yet.'}</Notice>
      )}
      <div className="grid gap-3">
        {sheets.data?.data.map((sheet) => (
          <Link key={sheet.id} to={`/app/attendance/${sheet.id}`} className="block">
            <Card className="space-y-1 p-4">
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
                {sheet.siteCode} · {sheetStatusLabel(sheet.status)}
              </p>
              <p className="font-medium text-brand-text">{formatShortDate(sheet.attendanceDate)} · {sheet.siteName}</p>
              <p className="text-sm text-slate-600">{sheet.projectNumber} · {sheet.projectName}</p>
              {sheet.summary && (
                <p className="text-sm text-slate-600">
                  Present {sheet.summary.presentCount} · Half day {sheet.summary.halfDayCount} · Effective {formatEffectiveHeadcount(sheet.summary.effectiveHeadcount)}
                </p>
              )}
              {sheet.submittedByName && <p className="text-sm text-slate-600">Submitted by {sheet.submittedByName}</p>}
            </Card>
          </Link>
        ))}
      </div>
      {totalPages > 1 && (
        <div className="flex items-center justify-between gap-3">
          <Button variant="secondary" className="min-h-11" disabled={page <= 0} onClick={() => setPage((current) => Math.max(0, current - 1))}>Previous</Button>
          <p className="text-sm text-slate-600">Page {page + 1} of {totalPages}</p>
          <Button variant="secondary" className="min-h-11" disabled={page + 1 >= totalPages} onClick={() => setPage((current) => current + 1)}>Next</Button>
        </div>
      )}
    </div>
  )
}
