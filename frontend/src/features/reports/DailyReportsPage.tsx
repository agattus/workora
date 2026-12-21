import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { Input } from '../../components/ui/input'
import { ApiClientError, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { DailySiteReportRecord, DailySiteReportStatus } from '../../lib/types'
import { formatShortDate } from '../operations/contractDates'
import { ErrorText, Notice } from '../operations/fields'
import { reportStatusLabel } from './reportDisplay'

const statuses: DailySiteReportStatus[] = ['DRAFT', 'SUBMITTED', 'REVIEWED', 'RETURNED']

export function DailyReportsPage() {
  const { user } = useAuth()
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [page, setPage] = useState(0)
  const assignedToMe = user?.role === 'SITE_SUPERVISOR'
  const reports = useQuery({
    queryKey: ['daily-reports', search, status, from, to, page, assignedToMe],
    queryFn: () => {
      const params = new URLSearchParams({ page: String(page), size: '20' })
      if (search.trim()) params.set('q', search.trim())
      if (status) params.set('status', status)
      if (from) params.set('from', from)
      if (to) params.set('to', to)
      if (assignedToMe) params.set('assignedToMe', 'true')
      return apiFetchPage<DailySiteReportRecord[]>(`/daily-reports?${params}`)
    },
  })
  const meta = reports.data?.meta
  const totalPages = meta?.totalPages ?? 0

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-brand-text">Daily reports</h1>
        <p className="mt-1 text-sm text-slate-600">
          {assignedToMe
            ? 'Diaries for sites you are currently assigned to.'
            : 'Site diaries on projects you can access.'}
        </p>
      </div>
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Input value={search} onChange={(event) => { setSearch(event.target.value); setPage(0) }} placeholder="Search site or project" aria-label="Search daily reports" className="min-h-11" />
        <select className="min-h-11 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={status} onChange={(event) => { setStatus(event.target.value); setPage(0) }} aria-label="Filter report status">
          <option value="">All statuses</option>
          {statuses.map((item) => <option key={item} value={item}>{reportStatusLabel(item)}</option>)}
        </select>
        <Input type="date" value={from} onChange={(event) => { setFrom(event.target.value); setPage(0) }} aria-label="From date" className="min-h-11" />
        <Input type="date" value={to} onChange={(event) => { setTo(event.target.value); setPage(0) }} aria-label="To date" className="min-h-11" />
      </div>
      {reports.isLoading && <Notice>Loading daily reports…</Notice>}
      {reports.isError && (
        <ErrorText>{reports.error instanceof ApiClientError ? reports.error.message : 'Unable to load daily reports.'}</ErrorText>
      )}
      {!reports.isError && reports.data?.data.length === 0 && (
        <Notice>{assignedToMe ? 'No reports on your assigned sites yet.' : 'No daily reports yet.'}</Notice>
      )}
      <div className="grid gap-3">
        {reports.data?.data.map((report) => (
          <Link key={report.id} to={`/app/daily-reports/${report.id}`} className="block">
            <Card className="space-y-1 p-4">
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
                {report.siteCode} · {reportStatusLabel(report.status)}
              </p>
              <p className="font-medium text-brand-text">{formatShortDate(report.reportDate)} · {report.siteName}</p>
              <p className="text-sm text-slate-600">{report.projectNumber} · {report.projectName}</p>
              {report.submittedByName && <p className="text-sm text-slate-600">Submitted by {report.submittedByName}</p>}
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
