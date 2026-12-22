import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { Input } from '../../components/ui/input'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetch, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { Member, WorkerRecord } from '../../lib/types'
import { ErrorText, Notice } from '../operations/fields'
import { workerSchema } from '../operations/schemas'
import { emptyWorkerForm, WorkerForm, workerPayload, type WorkerFormValue } from './WorkerForm'
import { employmentTypeLabel, employmentTypes, linkedLoginLabel, workerStatusLabel } from './workerDisplay'

export function WorkforcePage() {
  const { hasPermission } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const canWrite = hasPermission('workforce:write')
  const canLinkMembership = hasPermission('members:read')
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [employmentType, setEmploymentType] = useState('')
  const [page, setPage] = useState(0)
  const [form, setForm] = useState<WorkerFormValue>(emptyWorkerForm())
  const [error, setError] = useState<string | null>(null)
  const workers = useQuery({
    queryKey: ['workers', search, status, employmentType, page],
    queryFn: () => {
      const params = new URLSearchParams({ page: String(page), size: '20' })
      if (search.trim()) params.set('q', search.trim())
      if (status) params.set('status', status)
      if (employmentType) params.set('employmentType', employmentType)
      return apiFetchPage<WorkerRecord[]>(`/workers?${params}`)
    },
  })
  const members = useQuery({
    queryKey: ['members', 'workforce'],
    queryFn: () => apiFetchPage<Member[]>('/members?page=0&size=100'),
    enabled: canWrite && canLinkMembership,
  })
  const create = useMutation({
    mutationFn: () => apiFetch<WorkerRecord>('/workers', { method: 'POST', body: JSON.stringify(workerPayload(form)) }),
    onSuccess: () => {
      toast.push('Worker created')
      setForm(emptyWorkerForm())
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['workers'] })
    },
    onError: (reason: Error) => setError(reason.message),
  })
  const meta = workers.data?.meta
  const totalPages = meta?.totalPages ?? 0

  function submit() {
    const parsed = workerSchema.safeParse(form)
    if (!parsed.success) {
      setError(parsed.error.issues[0]?.message ?? 'Check the worker details')
      return
    }
    create.mutate()
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-brand-text">Workforce</h1>
        <p className="mt-1 text-sm text-slate-600">
          Company worker directory. A worker is a business person record, not a login. Creating a worker does not invite anyone.
          Use Settings → People to invite a Workora account.
        </p>
      </div>
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        <Input
          value={search}
          onChange={(event) => { setSearch(event.target.value); setPage(0) }}
          placeholder="Search code or name"
          aria-label="Search workers"
          className="min-h-11"
        />
        <select
          className="min-h-11 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
          value={employmentType}
          onChange={(event) => { setEmploymentType(event.target.value); setPage(0) }}
          aria-label="Filter worker type"
        >
          <option value="">All types</option>
          {employmentTypes.map((item) => <option key={item} value={item}>{employmentTypeLabel(item)}</option>)}
        </select>
        <select
          className="min-h-11 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
          value={status}
          onChange={(event) => { setStatus(event.target.value); setPage(0) }}
          aria-label="Filter worker status"
        >
          <option value="">All statuses</option>
          <option value="ACTIVE">Active</option>
          <option value="INACTIVE">Inactive</option>
        </select>
      </div>
      {canWrite && (
        <Card className="space-y-4 p-4">
          <h2 className="font-medium">New worker</h2>
          <WorkerForm
            value={form}
            onChange={setForm}
            onSubmit={submit}
            pending={create.isPending}
            submitLabel="Create worker"
            members={members.data?.data ?? []}
            canLinkMembership={canLinkMembership}
          />
          {error && <ErrorText>{error}</ErrorText>}
        </Card>
      )}
      {workers.isLoading && <Notice>Loading workers…</Notice>}
      {workers.isError && (
        <ErrorText>{workers.error instanceof ApiClientError ? workers.error.message : 'Unable to load workers.'}</ErrorText>
      )}
      {!workers.isError && workers.data?.data.length === 0 && (
        <Notice>{search || status || employmentType ? 'No workers match this search.' : 'No workers yet.'}</Notice>
      )}
      <div className="grid gap-3">
        {workers.data?.data.map((worker) => (
          <Link key={worker.id} to={`/app/workforce/${worker.id}`} className="block">
            <Card className="space-y-1 p-4">
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
                {worker.workerCode} · {employmentTypeLabel(worker.employmentType)} · {workerStatusLabel(worker.status)}
              </p>
              <p className="font-medium text-brand-text">{worker.fullName}</p>
              <p className="text-sm text-slate-600">
                {[worker.designation, worker.phone, worker.email].filter(Boolean).join(' · ') || 'No contact details'}
              </p>
              <p className="text-sm text-slate-600">{linkedLoginLabel(worker)}</p>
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
