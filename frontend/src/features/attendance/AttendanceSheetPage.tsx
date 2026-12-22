import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useMemo, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { ConfirmDialog } from '../../components/ui/confirm-dialog'
import { Input } from '../../components/ui/input'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetch, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { AttendanceSheetRecord, WorkerAttendanceEntry, WorkerAttendanceStatus, WorkerRecord } from '../../lib/types'
import { formatShortDate } from '../operations/contractDates'
import { ErrorText, Field, Notice } from '../operations/fields'
import { employmentTypeLabel } from '../workforce/workerDisplay'
import { attendanceStatusLabel, attendanceStatuses, sheetStatusLabel } from './attendanceDisplay'
import { AttendanceSummaryCard } from './AttendanceSummaryCard'

interface DraftEntry {
  workerId: string
  workerCode: string
  fullName: string
  employmentType: WorkerAttendanceEntry['employmentType']
  workerStatus: WorkerAttendanceEntry['workerStatus']
  status: WorkerAttendanceStatus
  remarks: string
}

function toDraft(entries: WorkerAttendanceEntry[]): DraftEntry[] {
  return entries.map((entry) => ({
    workerId: entry.workerId,
    workerCode: entry.workerCode,
    fullName: entry.fullName,
    employmentType: entry.employmentType,
    workerStatus: entry.workerStatus,
    status: entry.status,
    remarks: entry.remarks ?? '',
  }))
}

export function AttendanceSheetPage() {
  const { attendanceId = '' } = useParams()
  const { hasPermission } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const canSubmit = hasPermission('attendance:submit')
  const canReview = hasPermission('attendance:review')
  const canReadWorkers = hasPermission('workforce:read')
  const [draft, setDraft] = useState<DraftEntry[]>([])
  const [search, setSearch] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [returnNote, setReturnNote] = useState('')
  const [confirmSubmit, setConfirmSubmit] = useState(false)
  const [confirmReview, setConfirmReview] = useState(false)
  const [confirmReturn, setConfirmReturn] = useState(false)
  const sheet = useQuery({
    queryKey: ['attendance', attendanceId],
    queryFn: () => apiFetch<AttendanceSheetRecord>(`/attendance/${attendanceId}`),
    enabled: Boolean(attendanceId),
  })
  const workers = useQuery({
    queryKey: ['workers', 'attendance-picker', search],
    queryFn: () => {
      const params = new URLSearchParams({ page: '0', size: '20', status: 'ACTIVE' })
      if (search.trim()) params.set('q', search.trim())
      return apiFetchPage<WorkerRecord[]>(`/workers?${params}`)
    },
    enabled: canReadWorkers && Boolean(search.trim()),
  })

  useEffect(() => {
    if (sheet.data) setDraft(toDraft(sheet.data.entries ?? []))
  }, [sheet.data])

  const save = useMutation({
    mutationFn: () => apiFetch<AttendanceSheetRecord>(`/attendance/${attendanceId}`, {
      method: 'PATCH',
      body: JSON.stringify({
        version: sheet.data?.version ?? 0,
        entries: draft.map((entry) => ({
          workerId: entry.workerId,
          status: entry.status,
          remarks: entry.remarks.trim() || null,
        })),
      }),
    }),
    onSuccess: (saved) => {
      toast.push('Attendance saved')
      setError(null)
      queryClient.setQueryData(['attendance', attendanceId], saved)
      queryClient.invalidateQueries({ queryKey: ['attendance'] })
      queryClient.invalidateQueries({ queryKey: ['daily-reports'] })
    },
    onError: (reason: Error) => setError(reason.message),
  })
  const submit = useMutation({
    mutationFn: async () => {
      const saved = await apiFetch<AttendanceSheetRecord>(`/attendance/${attendanceId}`, {
        method: 'PATCH',
        body: JSON.stringify({
          version: sheet.data?.version ?? 0,
          entries: draft.map((entry) => ({
            workerId: entry.workerId,
            status: entry.status,
            remarks: entry.remarks.trim() || null,
          })),
        }),
      })
      queryClient.setQueryData(['attendance', attendanceId], saved)
      return apiFetch<AttendanceSheetRecord>(`/attendance/${attendanceId}/submit`, {
        method: 'POST',
        body: JSON.stringify({ version: saved.version }),
      })
    },
    onSuccess: (submitted) => {
      toast.push('Attendance submitted')
      setConfirmSubmit(false)
      setError(null)
      queryClient.setQueryData(['attendance', attendanceId], submitted)
      queryClient.invalidateQueries({ queryKey: ['attendance'] })
      queryClient.invalidateQueries({ queryKey: ['daily-reports'] })
    },
    onError: (reason: Error) => {
      setConfirmSubmit(false)
      setError(reason.message)
    },
  })
  const review = useMutation({
    mutationFn: () => apiFetch(`/attendance/${attendanceId}/review`, {
      method: 'POST',
      body: JSON.stringify({ version: sheet.data?.version ?? 0, note: returnNote.trim() || null }),
    }),
    onSuccess: () => {
      toast.push('Attendance reviewed')
      setConfirmReview(false)
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['attendance'] })
      queryClient.invalidateQueries({ queryKey: ['daily-reports'] })
    },
    onError: (reason: Error) => {
      setConfirmReview(false)
      setError(reason.message)
    },
  })
  const returnSheet = useMutation({
    mutationFn: () => apiFetch(`/attendance/${attendanceId}/return`, {
      method: 'POST',
      body: JSON.stringify({ version: sheet.data?.version ?? 0, note: returnNote.trim() }),
    }),
    onSuccess: () => {
      toast.push('Attendance returned')
      setConfirmReturn(false)
      setReturnNote('')
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['attendance'] })
      queryClient.invalidateQueries({ queryKey: ['daily-reports'] })
    },
    onError: (reason: Error) => {
      setConfirmReturn(false)
      setError(reason.message)
    },
  })

  const presentCount = draft.filter((entry) => entry.status === 'PRESENT').length
  const halfDayCount = draft.filter((entry) => entry.status === 'HALF_DAY').length
  const absentCount = draft.filter((entry) => entry.status === 'ABSENT').length
  const leaveCount = draft.filter((entry) => entry.status === 'LEAVE').length
  const liveSummary = useMemo(() => ({
    attendanceSheetId: sheet.data?.id ?? '',
    attendanceStatus: sheet.data?.status ?? 'DRAFT',
    presentCount,
    absentCount,
    halfDayCount,
    leaveCount,
    effectiveHeadcount: presentCount + halfDayCount * 0.5,
    source: 'ATTENDANCE_SHEET',
  }), [absentCount, halfDayCount, leaveCount, presentCount, sheet.data?.id, sheet.data?.status])

  if (sheet.isLoading) return <Notice>Loading attendance…</Notice>
  if (sheet.isError) {
    return <ErrorText>{sheet.error instanceof ApiClientError ? sheet.error.message : 'Unable to load this attendance sheet'}</ErrorText>
  }
  const record = sheet.data
  if (!record) return <Notice>Attendance sheet not found.</Notice>
  const editable = canSubmit && (record.status === 'DRAFT' || record.status === 'RETURNED')
  const persistBusy = save.isPending || submit.isPending
  const selectedIds = new Set(draft.map((entry) => entry.workerId))
  const searchResults = (workers.data?.data ?? []).filter((worker) => !selectedIds.has(worker.id))

  function updateEntry(workerId: string, patch: Partial<DraftEntry>) {
    setDraft((current) => current.map((entry) => (entry.workerId === workerId ? { ...entry, ...patch } : entry)))
  }

  function addWorker(worker: WorkerRecord) {
    setDraft((current) => {
      if (current.some((entry) => entry.workerId === worker.id)) return current
      return [...current, {
        workerId: worker.id,
        workerCode: worker.workerCode,
        fullName: worker.fullName,
        employmentType: worker.employmentType,
        workerStatus: worker.status,
        status: 'PRESENT',
        remarks: '',
      }]
    })
    setSearch('')
  }

  function markAllPresent() {
    setDraft((current) => current.map((entry) => ({ ...entry, status: 'PRESENT' as const })))
  }

  function removeWorker(workerId: string) {
    setDraft((current) => current.filter((entry) => entry.workerId !== workerId))
  }

  return (
    <div className="space-y-6">
      <div>
        <Link className="text-sm text-brand-blue" to="/app/attendance">Back to attendance</Link>
        <p className="mt-2 text-xs font-medium uppercase tracking-wide text-slate-500">
          {record.siteCode} · {sheetStatusLabel(record.status)}
        </p>
        <h1 className="text-2xl font-semibold text-brand-text">{formatShortDate(record.attendanceDate)} · {record.siteName}</h1>
        <p className="mt-1 text-sm text-slate-600">
          <Link className="text-brand-blue hover:underline" to={`/app/sites/${record.siteId}`}>{record.siteCode}</Link>
          {' · '}
          <Link className="text-brand-blue hover:underline" to={`/app/projects/${record.projectId}`}>{record.projectNumber}</Link>
          {' · '}{record.projectName}
        </p>
        {record.createdByName && <p className="mt-2 text-sm text-slate-600">Created by {record.createdByName}</p>}
        {record.submittedByName && record.submittedAt && (
          <p className="text-sm text-slate-600">Submitted by {record.submittedByName} · {new Date(record.submittedAt).toLocaleString()}</p>
        )}
        {record.reviewedByName && record.reviewedAt && (
          <p className="text-sm text-slate-600">Reviewed by {record.reviewedByName} · {new Date(record.reviewedAt).toLocaleString()}</p>
        )}
        {record.reviewNote && <p className="text-sm text-slate-600">Review note: {record.reviewNote}</p>}
        {record.lastReturnNote && (
          <p className="text-sm text-slate-600">Last return: {record.lastReturnNote}{record.lastReturnedByName ? ` · ${record.lastReturnedByName}` : ''}</p>
        )}
      </div>
      <Card className="space-y-3 p-4">
        <h2 className="font-medium">Named attendance</h2>
        <AttendanceSummaryCard summary={editable ? liveSummary : record.summary} />
      </Card>
      {editable ? (
        <Card className="space-y-4 p-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h2 className="font-medium">Workers</h2>
            <Button variant="secondary" className="min-h-11" disabled={draft.length === 0} onClick={markAllPresent}>
              Mark all present
            </Button>
          </div>
          {canReadWorkers && (
            <div>
              <Input
                value={search}
                onChange={(event) => setSearch(event.target.value)}
                placeholder="Search worker name or code"
                aria-label="Search workers"
                className="min-h-11"
              />
              {search.trim() && (
                <ul className="mt-2 divide-y divide-slate-100 rounded-lg border border-slate-200">
                  {workers.isLoading && <li className="px-3 py-2 text-sm text-slate-600">Searching workers…</li>}
                  {searchResults.map((worker) => (
                    <li key={worker.id}>
                      <button type="button" className="flex min-h-11 w-full items-center justify-between gap-3 px-3 py-2 text-left text-sm hover:bg-slate-50" onClick={() => addWorker(worker)}>
                        <span>
                          <span className="font-medium">{worker.fullName}</span>
                          {' · '}{worker.workerCode}
                          {' · '}{employmentTypeLabel(worker.employmentType)}
                        </span>
                        <span className="text-brand-blue">Add</span>
                      </button>
                    </li>
                  ))}
                  {!workers.isLoading && searchResults.length === 0 && (
                    <li className="px-3 py-2 text-sm text-slate-600">No matching active workers.</li>
                  )}
                </ul>
              )}
            </div>
          )}
          {draft.length === 0 && <Notice>No workers on this sheet yet. Search and add people from the workforce directory.</Notice>}
          <ul className="space-y-3">
            {draft.map((entry) => (
              <li key={entry.workerId} className="rounded-lg border border-slate-200 p-3">
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <div>
                    <p className="font-medium text-brand-text">{entry.fullName}</p>
                    <p className="text-sm text-slate-600">{entry.workerCode} · {employmentTypeLabel(entry.employmentType)}</p>
                  </div>
                  <Button variant="ghost" className="min-h-11" onClick={() => removeWorker(entry.workerId)}>Remove</Button>
                </div>
                <div className="mt-3 grid gap-3 sm:grid-cols-2">
                  <label className="text-sm">
                    <span className="mb-1 block text-slate-600">Status</span>
                    <select
                      className="min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
                      value={entry.status}
                      aria-label={`Attendance for ${entry.fullName}`}
                      onChange={(event) => updateEntry(entry.workerId, { status: event.target.value as WorkerAttendanceStatus })}
                    >
                      {attendanceStatuses.map((status) => (
                        <option key={status} value={status}>{attendanceStatusLabel(status)}</option>
                      ))}
                    </select>
                  </label>
                  <label className="text-sm">
                    <span className="mb-1 block text-slate-600">Remarks</span>
                    <Input
                      value={entry.remarks}
                      onChange={(event) => updateEntry(entry.workerId, { remarks: event.target.value })}
                      aria-label={`Remarks for ${entry.fullName}`}
                      className="min-h-11"
                    />
                  </label>
                </div>
              </li>
            ))}
          </ul>
          <div className="flex flex-wrap gap-2">
            <Button className="min-h-11" disabled={persistBusy} onClick={() => save.mutate()}>
              {save.isPending ? 'Saving…' : 'Save draft'}
            </Button>
            <Button className="min-h-11" disabled={draft.length === 0 || persistBusy} onClick={() => setConfirmSubmit(true)}>
              Submit attendance
            </Button>
          </div>
        </Card>
      ) : (
        <Card className="space-y-3 p-4">
          <h2 className="font-medium">Workers</h2>
          {record.entries.length === 0 && <Notice>No workers were recorded on this sheet.</Notice>}
          <ul className="space-y-2">
            {record.entries.map((entry) => (
              <li key={entry.workerId} className="rounded-lg border border-slate-200 px-3 py-2">
                <p className="font-medium text-brand-text">{entry.fullName}</p>
                <p className="text-sm text-slate-600">
                  {entry.workerCode} · {employmentTypeLabel(entry.employmentType)} · {attendanceStatusLabel(entry.status)}
                </p>
                {entry.remarks && <p className="text-sm text-slate-600">{entry.remarks}</p>}
              </li>
            ))}
          </ul>
        </Card>
      )}
      {canReview && record.status === 'SUBMITTED' && (
        <Card className="space-y-3 p-4">
          <h2 className="font-medium">Review</h2>
          <Field label="Note">
            <textarea
              className="min-h-20 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm"
              value={returnNote}
              onChange={(event) => setReturnNote(event.target.value)}
            />
          </Field>
          <div className="flex flex-wrap gap-2">
            <Button className="min-h-11" onClick={() => setConfirmReview(true)}>Mark reviewed</Button>
            <Button variant="danger" className="min-h-11" onClick={() => setConfirmReturn(true)}>Return attendance</Button>
          </div>
        </Card>
      )}
      {error && <ErrorText>{error}</ErrorText>}
      <ConfirmDialog
        open={confirmSubmit}
        title="Submit this attendance sheet?"
        description="Submitted attendance cannot be edited unless a reviewer returns it."
        confirmLabel="Submit"
        busy={persistBusy}
        onCancel={() => setConfirmSubmit(false)}
        onConfirm={() => submit.mutate()}
      />
      <ConfirmDialog
        open={confirmReview}
        title="Mark this attendance reviewed?"
        description="Reviewed attendance cannot be changed."
        confirmLabel="Review"
        busy={review.isPending}
        onCancel={() => setConfirmReview(false)}
        onConfirm={() => review.mutate()}
      />
      <ConfirmDialog
        open={confirmReturn}
        title="Return this attendance?"
        description={returnNote.trim() ? `Reason: ${returnNote.trim()}` : 'A return reason is required.'}
        confirmLabel="Return"
        busy={returnSheet.isPending}
        onCancel={() => setConfirmReturn(false)}
        onConfirm={() => {
          if (!returnNote.trim()) {
            setConfirmReturn(false)
            setError('A return reason is required')
            return
          }
          returnSheet.mutate()
        }}
      />
    </div>
  )
}
