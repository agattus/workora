import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { Input } from '../../components/ui/input'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetch, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { TenderListItem, TenderRecord } from '../../lib/types'
import { formatShortDate } from '../operations/contractDates'
import { ErrorText, Notice } from '../operations/fields'
import { tenderSchema } from '../operations/schemas'
import { emptyTenderForm, TenderForm, tenderPayload, type TenderFormValue } from './TenderForm'
import { moneyLabel, tenderStatusLabel, tenderStatuses, tenderTypeLabel } from './tenderDisplay'

export function TendersPage() {
  const { hasPermission } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const canWrite = hasPermission('tenders:write')
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [deadlineFrom, setDeadlineFrom] = useState('')
  const [deadlineTo, setDeadlineTo] = useState('')
  const [page, setPage] = useState(0)
  const [form, setForm] = useState<TenderFormValue>(emptyTenderForm())
  const [error, setError] = useState<string | null>(null)
  const tenders = useQuery({
    queryKey: ['tenders', search, status, deadlineFrom, deadlineTo, page],
    queryFn: () => {
      const params = new URLSearchParams({ page: String(page), size: '20' })
      if (search.trim()) params.set('q', search.trim())
      if (status) params.set('status', status)
      if (deadlineFrom) params.set('deadlineFrom', deadlineFrom)
      if (deadlineTo) params.set('deadlineTo', deadlineTo)
      return apiFetchPage<TenderListItem[]>(`/tenders?${params}`)
    },
  })
  const create = useMutation({
    mutationFn: () => apiFetch<TenderRecord>('/tenders', { method: 'POST', body: JSON.stringify(tenderPayload(form)) }),
    onSuccess: () => {
      toast.push('Tender created')
      setForm(emptyTenderForm(form.currency))
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['tenders'] })
    },
    onError: (reason: Error) => setError(reason.message),
  })
  const meta = tenders.data?.meta
  const totalPages = meta?.totalPages ?? 0
  const rows = tenders.data?.data ?? []
  const filtersActive = Boolean(search || status || deadlineFrom || deadlineTo)

  function submit() {
    const parsed = tenderSchema.safeParse(form)
    if (!parsed.success) {
      setError(parsed.error.issues[0]?.message ?? 'Check the tender details')
      return
    }
    create.mutate()
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-brand-text">Tenders</h1>
        <p className="mt-1 text-sm text-slate-600">
          Register opportunities, keep dates and commercial amounts, attach documents, and track eligibility. Status never changes just because a deadline has passed.
        </p>
      </div>
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <Input
          value={search}
          onChange={(event) => { setSearch(event.target.value); setPage(0) }}
          placeholder="Search title, reference, or issuer"
          aria-label="Search tenders"
          className="min-h-11"
        />
        <select
          className="min-h-11 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
          value={status}
          onChange={(event) => { setStatus(event.target.value); setPage(0) }}
          aria-label="Filter tender status"
        >
          <option value="">All statuses</option>
          {tenderStatuses.map((item) => <option key={item} value={item}>{tenderStatusLabel(item)}</option>)}
        </select>
        <Input type="date" value={deadlineFrom} onChange={(event) => { setDeadlineFrom(event.target.value); setPage(0) }} aria-label="Deadline from" className="min-h-11" />
        <Input type="date" value={deadlineTo} onChange={(event) => { setDeadlineTo(event.target.value); setPage(0) }} aria-label="Deadline to" className="min-h-11" />
      </div>
      {filtersActive && (
        <Button variant="secondary" className="min-h-11" onClick={() => { setSearch(''); setStatus(''); setDeadlineFrom(''); setDeadlineTo(''); setPage(0) }}>
          Clear filters
        </Button>
      )}
      {canWrite && (
        <Card className="space-y-4 p-4">
          <h2 className="font-medium">New tender</h2>
          <TenderForm value={form} onChange={setForm} onSubmit={submit} pending={create.isPending} submitLabel="Create tender" />
          {error && <ErrorText>{error}</ErrorText>}
        </Card>
      )}
      {tenders.isLoading && <Notice>Loading tenders…</Notice>}
      {tenders.isError && (
        <ErrorText>{tenders.error instanceof ApiClientError ? tenders.error.message : 'Unable to load tenders.'}</ErrorText>
      )}
      {!tenders.isError && !tenders.isLoading && rows.length === 0 && (
        <Notice>{filtersActive ? 'No tenders match this search.' : 'No tenders yet.'}</Notice>
      )}
      <div className="grid gap-3">
        {rows.map((tender) => (
          <Card key={tender.id} className="space-y-1 p-4">
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
              {tender.tenderReference || 'No reference'} · {tenderStatusLabel(tender.status)}
            </p>
            <h2 className="font-medium">
              <Link className="hover:underline" to={`/app/tenders/${tender.id}`}>{tender.title}</Link>
            </h2>
            <p className="text-sm text-slate-600">
              {[tender.issuingOrganization, tender.location, tenderTypeLabel(tender.tenderType)].filter(Boolean).join(' · ')}
            </p>
            <p className="text-sm text-slate-600">
              {[
                moneyLabel(tender.currency, tender.estimatedValue),
                tender.submissionDeadline ? `Deadline ${formatShortDate(tender.submissionDeadline)}` : null,
              ].filter(Boolean).join(' · ') || 'No value or deadline yet'}
            </p>
          </Card>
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
