import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '../../components/ui/button'
import { ConfirmDialog } from '../../components/ui/confirm-dialog'
import { Input } from '../../components/ui/input'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetch } from '../../lib/api'
import type { DocumentRecord, TenderRequirementCategory, TenderRequirementRecord, TenderRequirementStatus } from '../../lib/types'
import { ErrorText, Field, Notice } from '../operations/fields'
import { tenderRequirementSchema } from '../operations/schemas'
import { requirementCategories, requirementCategoryLabel, requirementStatusLabel, requirementStatuses } from './tenderDisplay'

interface ChecklistForm {
  title: string
  description: string
  category: TenderRequirementCategory
  mandatory: boolean
  status: TenderRequirementStatus
  notes: string
  supportingDocumentId: string
}

function emptyForm(): ChecklistForm {
  return {
    title: '',
    description: '',
    category: 'TECHNICAL',
    mandatory: true,
    status: 'NOT_STARTED',
    notes: '',
    supportingDocumentId: '',
  }
}

export function TenderChecklist({
  tenderId,
  canWrite,
  documents,
}: {
  tenderId: string
  canWrite: boolean
  documents: DocumentRecord[]
}) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [form, setForm] = useState<ChecklistForm>(emptyForm())
  const [error, setError] = useState<string | null>(null)
  const [pendingDelete, setPendingDelete] = useState<TenderRequirementRecord | null>(null)
  const requirements = useQuery({
    queryKey: ['tender-requirements', tenderId],
    queryFn: () => apiFetch<TenderRequirementRecord[]>(`/tenders/${tenderId}/requirements`),
  })
  const create = useMutation({
    mutationFn: () => apiFetch(`/tenders/${tenderId}/requirements`, {
      method: 'POST',
      body: JSON.stringify(payload(form)),
    }),
    onSuccess: () => {
      toast.push('Requirement added')
      setForm(emptyForm())
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['tender-requirements', tenderId] })
    },
    onError: (reason: Error) => setError(reason.message),
  })
  const update = useMutation({
    mutationFn: ({ id, body }: { id: string; body: ReturnType<typeof payload> }) =>
      apiFetch(`/tenders/${tenderId}/requirements/${id}`, { method: 'PATCH', body: JSON.stringify(body) }),
    onSuccess: () => {
      toast.push('Requirement updated')
      queryClient.invalidateQueries({ queryKey: ['tender-requirements', tenderId] })
    },
    onError: (reason: Error) => {
      toast.push(reason.message, 'error')
      queryClient.invalidateQueries({ queryKey: ['tender-requirements', tenderId] })
    },
  })
  const remove = useMutation({
    mutationFn: (id: string) => apiFetch(`/tenders/${tenderId}/requirements/${id}`, { method: 'DELETE' }),
    onSuccess: () => {
      toast.push('Requirement removed')
      setPendingDelete(null)
      queryClient.invalidateQueries({ queryKey: ['tender-requirements', tenderId] })
    },
    onError: (reason: Error) => {
      toast.push(reason.message, 'error')
      setPendingDelete(null)
      queryClient.invalidateQueries({ queryKey: ['tender-requirements', tenderId] })
    },
  })

  function submit() {
    const parsed = tenderRequirementSchema.safeParse(form)
    if (!parsed.success) {
      setError(parsed.error.issues[0]?.message ?? 'Check the requirement')
      return
    }
    create.mutate()
  }

  const rows = requirements.data ?? []

  return (
    <div className="space-y-4">
      <div>
        <h2 className="font-medium">Eligibility checklist</h2>
        <p className="text-sm text-slate-600">
          Maintain these items yourself. Uploading a document does not mark a requirement satisfied.
        </p>
      </div>
      {requirements.isLoading && <Notice>Loading requirements…</Notice>}
      {requirements.isError && (
        <ErrorText>{requirements.error instanceof ApiClientError ? requirements.error.message : 'Unable to load requirements'}</ErrorText>
      )}
      {canWrite && (
        <div className="grid gap-3 md:grid-cols-2">
          <Field label="Requirement">
            <Input value={form.title} onChange={(event) => setForm({ ...form, title: event.target.value })} className="min-h-11" />
          </Field>
          <Field label="Category">
            <select
              className="min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
              value={form.category}
              onChange={(event) => setForm({ ...form, category: event.target.value as TenderRequirementCategory })}
              aria-label="Requirement category"
            >
              {requirementCategories.map((item) => <option key={item} value={item}>{requirementCategoryLabel(item)}</option>)}
            </select>
          </Field>
          <Field label="Status">
            <select
              className="min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
              value={form.status}
              onChange={(event) => setForm({ ...form, status: event.target.value as TenderRequirementStatus })}
              aria-label="Requirement status"
            >
              {requirementStatuses.map((item) => <option key={item} value={item}>{requirementStatusLabel(item)}</option>)}
            </select>
          </Field>
          <Field label="Supporting document">
            <select
              className="min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
              value={form.supportingDocumentId}
              onChange={(event) => setForm({ ...form, supportingDocumentId: event.target.value })}
              aria-label="Supporting document"
            >
              <option value="">None</option>
              {documents.map((document) => (
                <option key={document.id} value={document.id}>{document.originalFilename}</option>
              ))}
            </select>
          </Field>
          <div className="md:col-span-2">
            <Field label="Description">
              <Input value={form.description} onChange={(event) => setForm({ ...form, description: event.target.value })} className="min-h-11" />
            </Field>
          </div>
          <div className="md:col-span-2">
            <Field label="Notes">
              <Input value={form.notes} onChange={(event) => setForm({ ...form, notes: event.target.value })} className="min-h-11" />
            </Field>
          </div>
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={form.mandatory} onChange={(event) => setForm({ ...form, mandatory: event.target.checked })} />
            Mandatory
          </label>
          <div>
            <Button className="min-h-11" disabled={create.isPending} onClick={submit}>Add requirement</Button>
          </div>
          {error && <div className="md:col-span-2"><ErrorText>{error}</ErrorText></div>}
        </div>
      )}
      {rows.length === 0 && !requirements.isLoading && <Notice>No eligibility items yet.</Notice>}
      <ul className="space-y-3">
        {rows.map((item) => (
          <li key={item.id} className="space-y-2 rounded-lg border border-slate-200 p-3">
            <p className="font-medium">{item.title}</p>
            <p className="text-sm text-slate-600">
              {requirementCategoryLabel(item.category)} · {item.mandatory ? 'Mandatory' : 'Optional'} · {requirementStatusLabel(item.status)}
              {item.supportingDocumentName ? ` · ${item.supportingDocumentName}` : ''}
            </p>
            {item.description && <p className="text-sm text-slate-600">{item.description}</p>}
            {item.notes && <p className="text-sm text-slate-600">{item.notes}</p>}
            {canWrite && (
              <div className="flex flex-wrap gap-2">
                <select
                  className="min-h-11 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                  value={item.status}
                  disabled={update.isPending || remove.isPending}
                  aria-label={`Status for ${item.title}`}
                  onChange={(event) => update.mutate({
                    id: item.id,
                    body: payload({
                      title: item.title,
                      description: item.description ?? '',
                      category: item.category,
                      mandatory: item.mandatory,
                      status: event.target.value as TenderRequirementStatus,
                      notes: item.notes ?? '',
                      supportingDocumentId: item.supportingDocumentId ?? '',
                    }, item.version),
                  })}
                >
                  {requirementStatuses.map((status) => <option key={status} value={status}>{requirementStatusLabel(status)}</option>)}
                </select>
                <select
                  className="min-h-11 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                  value={item.supportingDocumentId ?? ''}
                  disabled={update.isPending || remove.isPending}
                  aria-label={`Supporting document for ${item.title}`}
                  onChange={(event) => update.mutate({
                    id: item.id,
                    body: payload({
                      title: item.title,
                      description: item.description ?? '',
                      category: item.category,
                      mandatory: item.mandatory,
                      status: item.status,
                      notes: item.notes ?? '',
                      supportingDocumentId: event.target.value,
                    }, item.version),
                  })}
                >
                  <option value="">No document</option>
                  {documents.map((document) => (
                    <option key={document.id} value={document.id}>{document.originalFilename}</option>
                  ))}
                </select>
                <Button variant="danger" disabled={update.isPending || remove.isPending} onClick={() => setPendingDelete(item)}>Remove</Button>
              </div>
            )}
          </li>
        ))}
      </ul>
      <ConfirmDialog
        open={Boolean(pendingDelete)}
        title="Remove this requirement?"
        description={pendingDelete ? `${pendingDelete.title} will be removed from the eligibility checklist. Linked documents are kept on the tender.` : ''}
        confirmLabel="Remove"
        tone="danger"
        busy={remove.isPending}
        onCancel={() => setPendingDelete(null)}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete.id)}
      />
    </div>
  )
}

function payload(form: ChecklistForm, version?: number) {
  return {
    title: form.title.trim(),
    description: form.description.trim() || null,
    category: form.category,
    mandatory: form.mandatory,
    status: form.status,
    notes: form.notes.trim() || null,
    supportingDocumentId: form.supportingDocumentId || null,
    version,
  }
}
