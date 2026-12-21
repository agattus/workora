import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetch, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { Company, DailySiteReportRecord, SiteRecord } from '../../lib/types'
import { formatShortDate } from '../operations/contractDates'
import { ErrorText, Notice } from '../operations/fields'
import { reportStatusLabel } from './reportDisplay'
import { isoDateInTimeZone } from './reportDate'

export function SiteDailyReportsCard({ site }: { site: SiteRecord }) {
  const { hasPermission } = useAuth()
  const canRead = hasPermission('reports:read')
  const canSubmit = hasPermission('reports:submit')
  const canReadCompany = hasPermission('company:read')
  const toast = useToast()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const company = useQuery({
    queryKey: ['company'],
    queryFn: () => apiFetch<Company>('/company'),
    enabled: canSubmit && canReadCompany,
  })
  const reports = useQuery({
    queryKey: ['site-daily-reports', site.id],
    queryFn: () => apiFetchPage<DailySiteReportRecord[]>(`/sites/${site.id}/daily-reports?page=0&size=5`),
    enabled: canRead,
  })
  const today = isoDateInTimeZone(company.data?.timezone)
  const existingToday = reports.data?.data.find((item) => item.reportDate === today)
  const siteOpen = site.status === 'PLANNED' || site.status === 'ACTIVE' || site.status === 'ON_HOLD'
  const create = useMutation({
    mutationFn: () => apiFetch<DailySiteReportRecord>(`/sites/${site.id}/daily-reports`, {
      method: 'POST',
      body: JSON.stringify({ reportDate: today }),
    }),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['daily-reports'] })
      queryClient.invalidateQueries({ queryKey: ['site-daily-reports', site.id] })
      navigate(`/app/daily-reports/${created.id}`)
    },
    onError: (reason: Error) => toast.push(reason.message, 'error'),
  })

  if (!canRead) return null

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="font-medium">Daily site reports</h2>
          <p className="text-sm text-slate-600">One diary per date. Photos stay on the report.</p>
        </div>
        {canSubmit && siteOpen && (
          existingToday ? (
            <Button variant="secondary" className="min-h-11" onClick={() => navigate(`/app/daily-reports/${existingToday.id}`)}>
              Open today’s report
            </Button>
          ) : (
            <Button className="min-h-11" disabled={create.isPending} onClick={() => create.mutate()}>
              {create.isPending ? 'Creating…' : 'Add today’s report'}
            </Button>
          )
        )}
      </div>
      {reports.isLoading && <Notice>Loading reports…</Notice>}
      {reports.isError && (
        <ErrorText>{reports.error instanceof ApiClientError ? reports.error.message : 'Unable to load reports'}</ErrorText>
      )}
      {!reports.isError && reports.data?.data.length === 0 && <Notice>No daily reports yet.</Notice>}
      <ul className="space-y-2">
        {reports.data?.data.map((report) => (
          <li key={report.id}>
            <Link to={`/app/daily-reports/${report.id}`} className="block rounded-lg border border-slate-200 px-3 py-2 text-sm hover:bg-slate-50">
              {formatShortDate(report.reportDate)} · {reportStatusLabel(report.status)}
            </Link>
          </li>
        ))}
      </ul>
      {(reports.data?.meta?.totalElements ?? 0) > 5 && (
        <Link className="text-sm text-brand-blue" to={`/app/daily-reports`}>View all daily reports</Link>
      )}
    </div>
  )
}
