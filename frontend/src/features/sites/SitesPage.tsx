import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Card } from '../../components/ui/card'
import { Input } from '../../components/ui/input'
import { apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { SiteRecord, SiteStatus } from '../../lib/types'
import { ErrorText, Notice } from '../operations/fields'
import { formatSiteDates, supervisorNames } from './siteDisplay'

const statuses: SiteStatus[] = ['PLANNED', 'ACTIVE', 'ON_HOLD', 'COMPLETED', 'CANCELLED']

export function SitesPage() {
  const { user } = useAuth()
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const assignedToMe = user?.role === 'SITE_SUPERVISOR'
  const sites = useQuery({
    queryKey: ['sites', search, status, assignedToMe],
    queryFn: () => {
      const params = new URLSearchParams({ page: '0', size: '50' })
      if (search.trim()) params.set('q', search.trim())
      if (status) params.set('status', status)
      if (assignedToMe) params.set('assignedToMe', 'true')
      return apiFetchPage<SiteRecord[]>(`/sites?${params}`)
    },
  })

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-brand-text">Sites</h1>
        <p className="mt-1 text-sm text-slate-600">
          {assignedToMe
            ? 'Sites you are currently assigned to. Open a site for details, people, and files.'
            : 'Work locations on projects you can access. Open a site for details, people, and files.'}
        </p>
      </div>
      <div className="grid gap-3 sm:grid-cols-[1fr_180px]">
        <Input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Search name, code, or project" aria-label="Search sites" className="min-h-11" />
        <select className="min-h-11 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={status} onChange={(event) => setStatus(event.target.value)} aria-label="Filter site status">
          <option value="">All statuses</option>
          {statuses.map((item) => <option key={item} value={item}>{item.replace('_', ' ')}</option>)}
        </select>
      </div>
      {sites.isLoading && <Notice>Loading sites…</Notice>}
      {sites.isError && <ErrorText>Unable to load sites.</ErrorText>}
      {sites.data?.data.length === 0 && (
        <Notice>{assignedToMe ? 'You are not assigned to a site.' : 'No sites yet.'}</Notice>
      )}
      <div className="grid gap-3">
        {sites.data?.data.map((site) => {
          const dates = formatSiteDates(site)
          const supervisors = supervisorNames(site)
          return (
            <Link key={site.id} to={`/app/sites/${site.id}`} className="block">
              <Card className="space-y-1 p-4">
                <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{site.siteCode} · {site.status.replace('_', ' ')}</p>
                <p className="font-medium text-brand-text">{site.name}</p>
                <p className="text-sm text-slate-600">{site.projectNumber} · {site.projectName}</p>
                {dates && <p className="text-sm text-slate-600">{dates}</p>}
                {supervisors && <p className="text-sm text-slate-600">Supervisor {supervisors}</p>}
                {site.currentAssignments.some((item) => item.membershipId === user?.membershipId) && (
                  <p className="text-xs font-medium text-brand-blue">Your site</p>
                )}
              </Card>
            </Link>
          )
        })}
      </div>
    </div>
  )
}
