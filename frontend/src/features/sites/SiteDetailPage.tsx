import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { Card } from '../../components/ui/card'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetch, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { Member, SiteRecord } from '../../lib/types'
import { DocumentPanel } from '../documents/DocumentPanel'
import { SiteAttendanceCard } from '../attendance/SiteAttendanceCard'
import { SiteDailyReportsCard } from '../reports/SiteDailyReportsCard'
import { ErrorText, Notice } from '../operations/fields'
import { siteSchema } from '../operations/schemas'
import { SiteAssignmentPanel } from './SiteAssignmentPanel'
import { emptySiteForm, SiteForm, sitePayload, type SiteFormValue } from './SiteForm'
import { formatSiteDates } from './siteDisplay'

function toForm(site: SiteRecord): SiteFormValue {
  return {
    name: site.name,
    siteCode: site.siteCode,
    description: site.description ?? '',
    addressLine1: site.addressLine1 ?? '',
    city: site.city ?? '',
    country: site.country ?? '',
    locationLabel: site.locationLabel ?? '',
    latitude: site.latitude == null ? '' : String(site.latitude),
    longitude: site.longitude == null ? '' : String(site.longitude),
    status: site.status,
    startDate: site.startDate ?? '',
    expectedCompletionDate: site.expectedCompletionDate ?? '',
  }
}

export function SiteDetailPage() {
  const { siteId = '' } = useParams()
  const { hasPermission } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const canWrite = hasPermission('sites:write')
  const canAssign = hasPermission('sites:assign')
  const canReadDocuments = hasPermission('documents:read')
  const [form, setForm] = useState<SiteFormValue>(emptySiteForm())
  const [error, setError] = useState<string | null>(null)
  const site = useQuery({
    queryKey: ['sites', siteId],
    queryFn: () => apiFetch<SiteRecord>(`/sites/${siteId}`),
    enabled: Boolean(siteId),
  })
  const people = useQuery({
    queryKey: ['members', 'assign'],
    queryFn: () => apiFetchPage<Member[]>('/members?page=0&size=100'),
    enabled: canAssign,
  })
  const save = useMutation({
    mutationFn: () => apiFetch(`/sites/${siteId}`, {
      method: 'PATCH',
      body: JSON.stringify(sitePayload(form, site.data?.version)),
    }),
    onSuccess: () => {
      toast.push('Site updated')
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['sites'] })
    },
    onError: (reason: Error) => setError(reason.message),
  })

  useEffect(() => {
    if (site.data) setForm(toForm(site.data))
  }, [site.data])

  if (site.isLoading) return <Notice>Loading site…</Notice>
  if (site.isError) {
    return <ErrorText>{site.error instanceof ApiClientError ? site.error.message : 'Unable to load this site'}</ErrorText>
  }
  const record = site.data
  if (!record) return <Notice>Site not found.</Notice>
  const dates = formatSiteDates(record)
  const address = [record.addressLine1, record.city, record.country].filter(Boolean).join(', ')

  function submit() {
    const parsed = siteSchema.safeParse(form)
    if (!parsed.success) {
      setError(parsed.error.issues[0]?.message ?? 'Check the site details')
      return
    }
    save.mutate()
  }

  return (
    <div className="space-y-6">
      <div>
        <Link className="text-sm text-brand-blue" to="/app/sites">Back to sites</Link>
        <p className="mt-2 text-xs font-medium uppercase tracking-wide text-slate-500">{record.siteCode} · {record.status.replace('_', ' ')}</p>
        <h1 className="text-2xl font-semibold text-brand-text">{record.name}</h1>
        <p className="mt-1 text-sm text-slate-600">
          <Link className="text-brand-blue hover:underline" to={`/app/projects/${record.projectId}`}>{record.projectNumber}</Link>
          {' · '}{record.projectName}
        </p>
        {dates && <p className="mt-2 text-sm text-slate-600">{dates}</p>}
        {record.locationLabel && <p className="mt-1 text-sm text-slate-600">{record.locationLabel}</p>}
        {address && <p className="mt-1 text-sm text-slate-600">{address}</p>}
        {record.latitude != null && record.longitude != null && (
          <p className="mt-1 text-sm text-slate-600">{record.latitude}, {record.longitude}</p>
        )}
        {record.description && <p className="mt-3 text-sm text-slate-700">{record.description}</p>}
      </div>
      {canWrite && (
        <Card className="space-y-3 p-4">
          <h2 className="font-medium">Edit site</h2>
          <SiteForm value={form} onChange={setForm} onSubmit={submit} pending={save.isPending} submitLabel="Save site" />
        </Card>
      )}
      <Card className="p-4">
        <SiteAssignmentPanel siteId={record.id} people={people.data?.data ?? []} canAssign={canAssign} />
      </Card>
      {canReadDocuments && (
        <Card className="p-4">
          <DocumentPanel entityType="SITE" entityId={record.id} />
        </Card>
      )}
      <Card className="p-4">
        <SiteAttendanceCard site={record} />
      </Card>
      <Card className="p-4">
        <SiteDailyReportsCard site={record} />
      </Card>
      {error && <ErrorText>{error}</ErrorText>}
    </div>
  )
}
