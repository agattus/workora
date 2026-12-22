import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useToast } from '../../components/Toast'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { ConfirmDialog } from '../../components/ui/confirm-dialog'
import { ApiClientError, apiFetch, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { DocumentRecord, TenderRecord, TenderStatus, TenderStatusHistoryItem } from '../../lib/types'
import { DocumentPanel } from '../documents/DocumentPanel'
import { tenderDocumentCategories } from '../documents/documentDisplay'
import { formatShortDate } from '../operations/contractDates'
import { ErrorText, Field, Notice } from '../operations/fields'
import { tenderSchema } from '../operations/schemas'
import { TenderChecklist } from './TenderChecklist'
import { emptyTenderForm, TenderForm, tenderPayload, type TenderFormValue } from './TenderForm'
import { tenderStatusLabel } from './tenderDisplay'

function toForm(tender: TenderRecord): TenderFormValue {
  const details = tender.industryDetails ?? {}
  return {
    tenderReference: tender.tenderReference ?? '',
    title: tender.title,
    description: tender.description ?? '',
    issuingOrganization: tender.issuingOrganization ?? '',
    department: tender.department ?? '',
    location: tender.location ?? '',
    industry: tender.industry ?? '',
    tenderType: tender.tenderType,
    estimatedValue: tender.estimatedValue ?? '',
    currency: tender.currency,
    emdAmount: tender.emdAmount ?? '',
    tenderFee: tender.tenderFee ?? '',
    publicationDate: tender.publicationDate ?? '',
    documentDownloadDeadline: tender.documentDownloadDeadline ?? '',
    clarificationDeadline: tender.clarificationDeadline ?? '',
    submissionDeadline: tender.submissionDeadline ?? '',
    openingDate: tender.openingDate ?? '',
    expectedCompletionPeriod: tender.expectedCompletionPeriod ?? '',
    internalNotes: tender.internalNotes ?? '',
    zone: String(details.zone ?? ''),
    packageNumber: String(details.packageNumber ?? ''),
  }
}

export function TenderDetailPage() {
  const { tenderId = '' } = useParams()
  const { hasPermission } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const canWrite = hasPermission('tenders:write')
  const canManageStatus = hasPermission('tenders:manage_status')
  const canReadDocuments = hasPermission('documents:read')
  const canWriteDocuments = hasPermission('documents:write')
  const [form, setForm] = useState<TenderFormValue>(emptyTenderForm())
  const [error, setError] = useState<string | null>(null)
  const [pendingStatus, setPendingStatus] = useState<TenderStatus | null>(null)
  const [reopenOpen, setReopenOpen] = useState(false)
  const [statusReason, setStatusReason] = useState('')
  const [reasonError, setReasonError] = useState<string | null>(null)
  const tender = useQuery({
    queryKey: ['tenders', tenderId],
    queryFn: () => apiFetch<TenderRecord>(`/tenders/${tenderId}`),
    enabled: Boolean(tenderId),
  })
  const history = useQuery({
    queryKey: ['tender-history', tenderId],
    queryFn: () => apiFetch<TenderStatusHistoryItem[]>(`/tenders/${tenderId}/history`),
    enabled: Boolean(tenderId),
  })
  const documents = useQuery({
    queryKey: ['documents', 'TENDER', tenderId],
    queryFn: () => apiFetchPage<DocumentRecord[]>(`/documents?entityType=TENDER&entityId=${tenderId}&size=50`),
    enabled: canReadDocuments && Boolean(tenderId),
  })

  useEffect(() => {
    if (tender.data) setForm(toForm(tender.data))
  }, [tender.data])

  const save = useMutation({
    mutationFn: () => apiFetch<TenderRecord>(`/tenders/${tenderId}`, {
      method: 'PATCH',
      body: JSON.stringify(tenderPayload(form, tender.data?.version, tender.data?.industryDetails)),
    }),
    onSuccess: (updated) => {
      toast.push('Tender updated')
      setError(null)
      setForm(toForm(updated))
      queryClient.setQueryData(['tenders', tenderId], updated)
      queryClient.invalidateQueries({ queryKey: ['tenders'] })
    },
    onError: (reason: Error) => {
      setError(reason.message)
      if (reason instanceof ApiClientError && reason.status === 409) {
        queryClient.invalidateQueries({ queryKey: ['tenders', tenderId] })
      }
    },
  })
  const changeStatus = useMutation({
    mutationFn: ({ status, reopen, reason }: { status: TenderStatus; reopen: boolean; reason?: string }) =>
      apiFetch<TenderRecord>(`/tenders/${tenderId}/status`, {
        method: 'POST',
        body: JSON.stringify({ status, reopen, reason: reason || null, version: tender.data?.version }),
      }),
    onSuccess: (updated, variables) => {
      toast.push(variables.reopen ? 'Tender reopened' : 'Tender status updated')
      setPendingStatus(null)
      setReopenOpen(false)
      setStatusReason('')
      setForm(toForm(updated))
      queryClient.setQueryData(['tenders', tenderId], updated)
      queryClient.invalidateQueries({ queryKey: ['tenders'] })
      queryClient.invalidateQueries({ queryKey: ['tender-history', tenderId] })
    },
    onError: (reason: Error) => {
      setPendingStatus(null)
      setReopenOpen(false)
      setError(reason.message)
      if (reason instanceof ApiClientError && reason.status === 409) {
        queryClient.invalidateQueries({ queryKey: ['tenders', tenderId] })
      }
    },
  })

  if (tender.isLoading) return <Notice>Loading tender…</Notice>
  if (tender.isError) {
    return <ErrorText>{tender.error instanceof ApiClientError ? tender.error.message : 'Unable to load this tender'}</ErrorText>
  }
  const record = tender.data
  if (!record) return <Notice>Tender not found.</Notice>
  const locked = !record.editable
  const needsReason = pendingStatus === 'AWARDED' || pendingStatus === 'NOT_AWARDED' || pendingStatus === 'CANCELLED'

  function submit() {
    const parsed = tenderSchema.safeParse(form)
    if (!parsed.success) {
      setError(parsed.error.issues[0]?.message ?? 'Check the tender details')
      return
    }
    save.mutate()
  }

  function requestStatus(status: TenderStatus) {
    const reasonRequired = status === 'AWARDED' || status === 'NOT_AWARDED' || status === 'CANCELLED'
    if (reasonRequired && !statusReason.trim()) {
      setReasonError('Add a reason for this status change — it is recorded in the tender history.')
      return
    }
    setReasonError(null)
    setPendingStatus(status)
  }

  function requestReopen() {
    if (!statusReason.trim()) {
      setReasonError('Add a reason for reopening — it is recorded in the tender history.')
      return
    }
    setReasonError(null)
    setReopenOpen(true)
  }

  return (
    <div className="space-y-6">
      <div>
        <p className="text-sm text-slate-600"><Link to="/app/tenders" className="hover:underline">Tenders</Link></p>
        <h1 className="text-2xl font-semibold text-brand-text">{record.title}</h1>
        <p className="mt-1 text-sm text-slate-600">
          {record.tenderReference || 'No reference'} · {tenderStatusLabel(record.status)}
          {record.submissionDeadline ? ` · Deadline ${formatShortDate(record.submissionDeadline)}` : ''}
        </p>
      </div>
      {canManageStatus && record.allowedTransitions.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {record.allowedTransitions.map((status) => (
            <Button key={status} variant="secondary" className="min-h-11" disabled={changeStatus.isPending} onClick={() => requestStatus(status)}>
              Mark {tenderStatusLabel(status).toLowerCase()}
            </Button>
          ))}
        </div>
      )}
      {canManageStatus && record.reopenAllowed && (
        <Button variant="secondary" className="min-h-11" disabled={changeStatus.isPending} onClick={requestReopen}>Reopen tender</Button>
      )}
      {canManageStatus && (
        <Field label="Status change reason">
          <textarea
            className="min-h-20 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm"
            value={statusReason}
            maxLength={2000}
            onChange={(event) => { setStatusReason(event.target.value); setReasonError(null) }}
            placeholder="Required when awarding, rejecting, cancelling, or reopening"
          />
        </Field>
      )}
      {reasonError && <ErrorText>{reasonError}</ErrorText>}
      <Card className="space-y-4 p-4">
        <TenderForm
          value={form}
          onChange={setForm}
          onSubmit={submit}
          pending={save.isPending}
          submitLabel="Save tender"
          locked={locked || !canWrite}
        />
        {locked && (record.status === 'SUBMITTED'
          ? <Notice>Fields are locked after submission. The checklist and documents can still be updated.</Notice>
          : <Notice>This tender is closed.{canManageStatus ? ' Reopen it to edit the register details.' : ' Register details can no longer be edited.'}</Notice>)}
        {error && <ErrorText>{error}</ErrorText>}
      </Card>
      {canReadDocuments && (
        <Card className="p-4">
          <DocumentPanel
            entityType="TENDER"
            entityId={tenderId}
            canMutate={canWrite && record.checklistEditable && canWriteDocuments}
            heading="Tender documents"
            categories={[...tenderDocumentCategories]}
            defaultCategory="TENDER"
          />
          <p className="mt-2 text-sm text-slate-600">Original files are kept. Upload a new file for a corrigendum or revision.</p>
        </Card>
      )}
      <Card className="p-4">
        <TenderChecklist
          tenderId={tenderId}
          canWrite={canWrite && record.checklistEditable}
          documents={documents.data?.data ?? []}
        />
      </Card>
      <Card className="space-y-3 p-4">
        <h2 className="font-medium">Status history</h2>
        {history.isLoading && <Notice>Loading history…</Notice>}
        {history.isError && (
          <ErrorText>{history.error instanceof ApiClientError ? history.error.message : 'Unable to load status history'}</ErrorText>
        )}
        {history.data?.length === 0 && <Notice>No status changes yet.</Notice>}
        <ol className="space-y-2 text-sm">
          {history.data?.map((item) => (
            <li key={item.id}>
              <p className="font-medium">
                {item.fromStatus ? `${tenderStatusLabel(item.fromStatus)} → ${tenderStatusLabel(item.toStatus)}` : tenderStatusLabel(item.toStatus)}
                {item.reopen ? ' (reopened)' : ''}
              </p>
              <p className="text-slate-600">
                {item.actorName} · {new Date(item.createdAt).toLocaleString()}
                {item.reason ? ` · ${item.reason}` : ''}
              </p>
            </li>
          ))}
        </ol>
      </Card>
      <ConfirmDialog
        open={Boolean(pendingStatus)}
        title={pendingStatus ? `Mark this tender ${tenderStatusLabel(pendingStatus).toLowerCase()}?` : ''}
        description={needsReason ? 'This change is recorded in tender history, with the reason you entered.' : 'The server validates this transition. Invalid changes are rejected.'}
        confirmLabel="Update status"
        tone="primary"
        busy={changeStatus.isPending}
        onCancel={() => setPendingStatus(null)}
        onConfirm={() => pendingStatus && changeStatus.mutate({ status: pendingStatus, reopen: false, reason: statusReason })}
      />
      <ConfirmDialog
        open={reopenOpen}
        title="Reopen this tender?"
        description="Awarded, not-awarded, and cancelled tenders stay closed unless you reopen them with a reason. This is audited."
        confirmLabel="Reopen"
        tone="primary"
        busy={changeStatus.isPending}
        onCancel={() => setReopenOpen(false)}
        onConfirm={() => changeStatus.mutate({ status: 'UNDER_REVIEW', reopen: true, reason: statusReason })}
      />
    </div>
  )
}
