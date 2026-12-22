import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useToast } from '../../components/Toast'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { ConfirmDialog } from '../../components/ui/confirm-dialog'
import { ApiClientError, apiFetch, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { Member, WorkerRecord, WorkerStatus } from '../../lib/types'
import { formatShortDate } from '../operations/contractDates'
import { ErrorText, Notice } from '../operations/fields'
import { workerSchema } from '../operations/schemas'
import { emptyWorkerForm, WorkerForm, workerPayload, type WorkerFormValue } from './WorkerForm'
import { employmentTypeLabel, linkedLoginLabel, workerStatusLabel } from './workerDisplay'

function toForm(worker: WorkerRecord): WorkerFormValue {
  return {
    workerCode: worker.workerCode,
    fullName: worker.fullName,
    phone: worker.phone ?? '',
    email: worker.email ?? '',
    designation: worker.designation ?? '',
    employmentType: worker.employmentType,
    status: worker.status,
    joiningDate: worker.joiningDate ?? '',
    membershipId: worker.membershipId ?? '',
    notes: worker.notes ?? '',
  }
}

export function WorkerDetailPage() {
  const { workerId = '' } = useParams()
  const { hasPermission } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const canWrite = hasPermission('workforce:write')
  const canLinkMembership = hasPermission('members:read')
  const [form, setForm] = useState<WorkerFormValue>(emptyWorkerForm())
  const [error, setError] = useState<string | null>(null)
  const [confirmInactive, setConfirmInactive] = useState(false)
  const worker = useQuery({
    queryKey: ['workers', workerId],
    queryFn: () => apiFetch<WorkerRecord>(`/workers/${workerId}`),
    enabled: Boolean(workerId),
  })
  const members = useQuery({
    queryKey: ['members', 'workforce'],
    queryFn: () => apiFetchPage<Member[]>('/members?page=0&size=100'),
    enabled: canWrite && canLinkMembership,
  })
  const save = useMutation({
    mutationFn: (payload: ReturnType<typeof workerPayload>) => apiFetch<WorkerRecord>(`/workers/${workerId}`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    }),
    onSuccess: (updated) => {
      toast.push('Worker updated')
      setError(null)
      setConfirmInactive(false)
      setForm(toForm(updated))
      queryClient.invalidateQueries({ queryKey: ['workers'] })
    },
    onError: (reason: Error) => {
      setConfirmInactive(false)
      setError(reason.message)
    },
  })

  useEffect(() => {
    if (worker.data) setForm(toForm(worker.data))
  }, [worker.data])

  if (worker.isLoading) return <Notice>Loading worker…</Notice>
  if (worker.isError) {
    return <ErrorText>{worker.error instanceof ApiClientError ? worker.error.message : 'Unable to load this worker'}</ErrorText>
  }
  const record = worker.data
  if (!record) return <Notice>Worker not found.</Notice>
  const joining = formatShortDate(record.joiningDate)
  const version = record.version

  function submit() {
    const parsed = workerSchema.safeParse(form)
    if (!parsed.success) {
      setError(parsed.error.issues[0]?.message ?? 'Check the worker details')
      return
    }
    save.mutate(workerPayload(form, version))
  }

  function patchStatus(status: WorkerStatus) {
    save.mutate(workerPayload({ ...form, status }, version))
  }

  function unlinkLogin() {
    save.mutate(workerPayload({ ...form, membershipId: '' }, version))
  }

  return (
    <div className="space-y-6">
      <div>
        <Link className="text-sm text-brand-blue" to="/app/workforce">Back to workforce</Link>
        <p className="mt-2 text-xs font-medium uppercase tracking-wide text-slate-500">
          {record.workerCode} · {employmentTypeLabel(record.employmentType)} · {workerStatusLabel(record.status)}
        </p>
        <h1 className="text-2xl font-semibold text-brand-text">{record.fullName}</h1>
        {record.designation && <p className="mt-1 text-sm text-slate-600">{record.designation}</p>}
        <p className="mt-1 text-sm text-slate-600">{[record.phone, record.email].filter(Boolean).join(' · ') || 'No contact details'}</p>
        {joining && <p className="mt-1 text-sm text-slate-600">Joined {joining}</p>}
        <p className="mt-1 text-sm text-slate-600">Linked login: {linkedLoginLabel(record)}</p>
        {record.notes && <p className="mt-3 text-sm text-slate-700">{record.notes}</p>}
      </div>
      {canWrite && (
        <div className="flex flex-wrap gap-2">
          {record.status === 'ACTIVE' ? (
            <Button variant="danger" className="min-h-11" onClick={() => setConfirmInactive(true)}>Deactivate worker</Button>
          ) : (
            <Button className="min-h-11" onClick={() => patchStatus('ACTIVE')} disabled={save.isPending}>Reactivate worker</Button>
          )}
          {record.membershipId && (
            <Button variant="secondary" className="min-h-11" onClick={unlinkLogin} disabled={save.isPending}>Unlink login</Button>
          )}
        </div>
      )}
      {canWrite && (
        <Card className="space-y-3 p-4">
          <h2 className="font-medium">Edit worker</h2>
          <WorkerForm
            value={form}
            onChange={setForm}
            onSubmit={submit}
            pending={save.isPending}
            submitLabel="Save worker"
            members={members.data?.data ?? []}
            canLinkMembership={canLinkMembership}
          />
        </Card>
      )}
      {error && <ErrorText>{error}</ErrorText>}
      <ConfirmDialog
        open={confirmInactive}
        title="Deactivate this worker?"
        description="The worker stays in the directory and any linked login is unchanged. You can reactivate them later."
        confirmLabel="Deactivate"
        busy={save.isPending}
        onConfirm={() => patchStatus('INACTIVE')}
        onCancel={() => setConfirmInactive(false)}
      />
    </div>
  )
}
