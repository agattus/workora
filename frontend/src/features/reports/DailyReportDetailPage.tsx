import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { ConfirmDialog } from '../../components/ui/confirm-dialog'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetch } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { DailySiteReportRecord } from '../../lib/types'
import { DocumentPanel } from '../documents/DocumentPanel'
import { formatShortDate } from '../operations/contractDates'
import { ErrorText, Field, Notice } from '../operations/fields'
import { dailyReportSchema } from '../operations/schemas'
import { AttendanceSummaryCard } from '../attendance/AttendanceSummaryCard'
import { DailyReportForm, emptyDailyReportForm, type DailyReportFormValue } from './DailyReportForm'
import { countValue, reportStatusLabel } from './reportDisplay'

function toForm(report: DailySiteReportRecord): DailyReportFormValue {
  return {
    reportDate: report.reportDate,
    weather: report.weather ?? '',
    workDone: report.workDone ?? '',
    plannedNextDay: report.plannedNextDay ?? '',
    issues: report.issues ?? '',
    safetyNotes: report.safetyNotes ?? '',
    labourCount: report.labourCount == null ? '' : String(report.labourCount),
    staffCount: report.staffCount == null ? '' : String(report.staffCount),
    visitorCount: report.visitorCount == null ? '' : String(report.visitorCount),
  }
}

function payload(form: DailyReportFormValue, version: number) {
  return {
    reportDate: form.reportDate,
    weather: form.weather.trim() || null,
    workDone: form.workDone.trim() || null,
    plannedNextDay: form.plannedNextDay.trim() || null,
    issues: form.issues.trim() || null,
    safetyNotes: form.safetyNotes.trim() || null,
    labourCount: countValue(form.labourCount),
    staffCount: countValue(form.staffCount),
    visitorCount: countValue(form.visitorCount),
    version,
  }
}

export function DailyReportDetailPage() {
  const { reportId = '' } = useParams()
  const { hasPermission } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const canSubmit = hasPermission('reports:submit')
  const canReview = hasPermission('reports:review')
  const canReadDocuments = hasPermission('documents:read')
  const [form, setForm] = useState<DailyReportFormValue>(emptyDailyReportForm())
  const [error, setError] = useState<string | null>(null)
  const [returnNote, setReturnNote] = useState('')
  const [confirmSubmit, setConfirmSubmit] = useState(false)
  const [confirmReview, setConfirmReview] = useState(false)
  const [confirmReturn, setConfirmReturn] = useState(false)
  const report = useQuery({
    queryKey: ['daily-reports', reportId],
    queryFn: () => apiFetch<DailySiteReportRecord>(`/daily-reports/${reportId}`),
    enabled: Boolean(reportId),
  })

  useEffect(() => {
    if (report.data) setForm(toForm(report.data))
  }, [report.data])

  const save = useMutation({
    mutationFn: () => apiFetch(`/daily-reports/${reportId}`, {
      method: 'PATCH',
      body: JSON.stringify(payload(form, report.data?.version ?? 0)),
    }),
    onSuccess: () => {
      toast.push('Report saved')
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['daily-reports'] })
    },
    onError: (reason: Error) => setError(reason.message),
  })
  const submit = useMutation({
    mutationFn: async () => {
      const saved = await apiFetch<DailySiteReportRecord>(`/daily-reports/${reportId}`, {
        method: 'PATCH',
        body: JSON.stringify(payload(form, report.data?.version ?? 0)),
      })
      queryClient.setQueryData(['daily-reports', reportId], saved)
      return apiFetch<DailySiteReportRecord>(`/daily-reports/${reportId}/submit`, {
        method: 'POST',
        body: JSON.stringify({ version: saved.version }),
      })
    },
    onSuccess: (submitted) => {
      toast.push('Report submitted')
      setConfirmSubmit(false)
      setError(null)
      queryClient.setQueryData(['daily-reports', reportId], submitted)
      queryClient.invalidateQueries({ queryKey: ['daily-reports'] })
    },
    onError: (reason: Error) => {
      setConfirmSubmit(false)
      setError(reason.message)
    },
  })
  const review = useMutation({
    mutationFn: () => apiFetch(`/daily-reports/${reportId}/review`, {
      method: 'POST',
      body: JSON.stringify({ version: report.data?.version ?? 0, note: returnNote.trim() || null }),
    }),
    onSuccess: () => {
      toast.push('Report reviewed')
      setConfirmReview(false)
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['daily-reports'] })
    },
    onError: (reason: Error) => {
      setConfirmReview(false)
      setError(reason.message)
    },
  })
  const returnReport = useMutation({
    mutationFn: () => apiFetch(`/daily-reports/${reportId}/return`, {
      method: 'POST',
      body: JSON.stringify({ version: report.data?.version ?? 0, note: returnNote.trim() }),
    }),
    onSuccess: () => {
      toast.push('Report returned')
      setConfirmReturn(false)
      setReturnNote('')
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['daily-reports'] })
    },
    onError: (reason: Error) => {
      setConfirmReturn(false)
      setError(reason.message)
    },
  })

  if (report.isLoading) return <Notice>Loading report…</Notice>
  if (report.isError) {
    return <ErrorText>{report.error instanceof ApiClientError ? report.error.message : 'Unable to load this report'}</ErrorText>
  }
  const record = report.data
  if (!record) return <Notice>Report not found.</Notice>
  const editable = canSubmit && (record.status === 'DRAFT' || record.status === 'RETURNED')
  const attachmentsOpen = record.status === 'DRAFT' || record.status === 'RETURNED'
  const canMutatePhotos = attachmentsOpen && (hasPermission('documents:write') || canSubmit)
  const persistBusy = save.isPending || submit.isPending

  function validateForm() {
    const parsed = dailyReportSchema.safeParse(form)
    if (!parsed.success) {
      setError(parsed.error.issues[0]?.message ?? 'Check the report')
      return false
    }
    return true
  }

  function saveDraft() {
    if (persistBusy) return
    if (!validateForm()) return
    save.mutate()
  }

  function persistAndSubmit() {
    if (persistBusy) return
    if (!validateForm()) {
      setConfirmSubmit(false)
      return
    }
    submit.mutate()
  }

  return (
    <div className="space-y-6">
      <div>
        <Link className="text-sm text-brand-blue" to="/app/daily-reports">Back to daily reports</Link>
        <p className="mt-2 text-xs font-medium uppercase tracking-wide text-slate-500">
          {record.siteCode} · {reportStatusLabel(record.status)}
        </p>
        <h1 className="text-2xl font-semibold text-brand-text">{formatShortDate(record.reportDate)} · {record.siteName}</h1>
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
      {editable ? (
        <Card className="space-y-3 p-4">
          <h2 className="font-medium">Edit report</h2>
          <DailyReportForm value={form} onChange={setForm} onSubmit={saveDraft} pending={persistBusy} submitLabel="Save draft" />
          <Button className="min-h-11" disabled={!form.workDone.trim() || persistBusy} onClick={() => setConfirmSubmit(true)}>
            Submit report
          </Button>
        </Card>
      ) : (
        <Card className="space-y-3 p-4">
          <h2 className="font-medium">Diary</h2>
          {record.weather && <p className="text-sm text-slate-700">Weather: {record.weather}</p>}
          <p className="whitespace-pre-wrap text-sm text-slate-700">{record.workDone || 'No work recorded.'}</p>
          {record.plannedNextDay && <p className="text-sm text-slate-700">Next: {record.plannedNextDay}</p>}
          {record.issues && <p className="text-sm text-slate-700">Issues: {record.issues}</p>}
          {record.safetyNotes && <p className="text-sm text-slate-700">Safety: {record.safetyNotes}</p>}
          <p className="text-sm text-slate-600">
            Manual headcount {record.labourCount ?? '—'} · Supervisory {record.staffCount ?? '—'} · Visitors {record.visitorCount ?? '—'}
          </p>
        </Card>
      )}
      {record.attendanceSummary ? (
        <Card className="space-y-3 p-4">
          <div>
            <h2 className="font-medium">Named attendance</h2>
            <p className="text-sm text-slate-600">
              Source of truth for named workers. It does not overwrite the manual headcount above.
            </p>
          </div>
          <AttendanceSummaryCard summary={record.attendanceSummary} labourCount={record.labourCount} />
          <Link className="text-sm text-brand-blue" to={`/app/attendance/${record.attendanceSummary.attendanceSheetId}`}>
            Open attendance sheet
          </Link>
        </Card>
      ) : (
        <Card className="space-y-2 p-4">
          <h2 className="font-medium">Named attendance</h2>
          <p className="text-sm text-slate-600">No named attendance sheet for this date yet. Manual headcount stays as entered.</p>
          <Link className="text-sm text-brand-blue" to={`/app/sites/${record.siteId}`}>Open site attendance</Link>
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
            <Button variant="danger" className="min-h-11" onClick={() => setConfirmReturn(true)}>Return report</Button>
          </div>
        </Card>
      )}
      {canReadDocuments && (
        <Card className="p-4">
          <DocumentPanel entityType="SITE_REPORT" entityId={record.id} canMutate={canMutatePhotos} heading="Photos" />
        </Card>
      )}
      {error && <ErrorText>{error}</ErrorText>}
      <ConfirmDialog
        open={confirmSubmit}
        title="Submit this report?"
        description="Submitted reports cannot be edited unless a reviewer returns them."
        confirmLabel="Submit"
        busy={persistBusy}
        onCancel={() => setConfirmSubmit(false)}
        onConfirm={persistAndSubmit}
      />
      <ConfirmDialog
        open={confirmReview}
        title="Mark this report reviewed?"
        description="Reviewed reports cannot be changed."
        confirmLabel="Review"
        busy={review.isPending}
        onCancel={() => setConfirmReview(false)}
        onConfirm={() => review.mutate()}
      />
      <ConfirmDialog
        open={confirmReturn}
        title="Return this report?"
        description={returnNote.trim() ? `Reason: ${returnNote.trim()}` : 'A return reason is required.'}
        confirmLabel="Return"
        busy={returnReport.isPending}
        onCancel={() => setConfirmReturn(false)}
        onConfirm={() => {
          if (!returnNote.trim()) {
            setConfirmReturn(false)
            setError('A return reason is required')
            return
          }
          returnReport.mutate()
        }}
      />
    </div>
  )
}
