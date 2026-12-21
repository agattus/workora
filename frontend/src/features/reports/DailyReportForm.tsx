import { Button } from '../../components/ui/button'
import { Input } from '../../components/ui/input'
import { Field } from '../operations/fields'

export interface DailyReportFormValue {
  reportDate: string
  weather: string
  workDone: string
  plannedNextDay: string
  issues: string
  safetyNotes: string
  labourCount: string
  staffCount: string
  visitorCount: string
}

export function emptyDailyReportForm(reportDate = ''): DailyReportFormValue {
  return {
    reportDate,
    weather: '',
    workDone: '',
    plannedNextDay: '',
    issues: '',
    safetyNotes: '',
    labourCount: '',
    staffCount: '',
    visitorCount: '',
  }
}

export function DailyReportForm({
  value,
  onChange,
  onSubmit,
  pending,
  submitLabel,
  lockedDate,
}: {
  value: DailyReportFormValue
  onChange: (value: DailyReportFormValue) => void
  onSubmit: () => void
  pending: boolean
  submitLabel: string
  lockedDate?: boolean
}) {
  function set<K extends keyof DailyReportFormValue>(key: K, next: DailyReportFormValue[K]) {
    onChange({ ...value, [key]: next })
  }

  return (
    <form
      className="grid gap-3"
      onSubmit={(event) => {
        event.preventDefault()
        onSubmit()
      }}
    >
      <Field label="Report date">
        <Input
          type="date"
          value={value.reportDate}
          onChange={(event) => set('reportDate', event.target.value)}
          className="min-h-11"
          required
          disabled={lockedDate}
        />
      </Field>
      <Field label="Weather or working conditions">
        <Input value={value.weather} onChange={(event) => set('weather', event.target.value)} className="min-h-11" />
      </Field>
      <Field label="Work done">
        <textarea
          className="min-h-28 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm"
          value={value.workDone}
          onChange={(event) => set('workDone', event.target.value)}
        />
      </Field>
      <Field label="Plan for next day">
        <textarea
          className="min-h-20 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm"
          value={value.plannedNextDay}
          onChange={(event) => set('plannedNextDay', event.target.value)}
        />
      </Field>
      <Field label="Issues">
        <textarea
          className="min-h-20 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm"
          value={value.issues}
          onChange={(event) => set('issues', event.target.value)}
        />
      </Field>
      <Field label="Safety notes">
        <textarea
          className="min-h-20 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm"
          value={value.safetyNotes}
          onChange={(event) => set('safetyNotes', event.target.value)}
        />
      </Field>
      <div className="grid gap-3 sm:grid-cols-3">
        <Field label="Workforce headcount">
          <Input inputMode="numeric" value={value.labourCount} onChange={(event) => set('labourCount', event.target.value)} className="min-h-11" />
        </Field>
        <Field label="Supervisory headcount">
          <Input inputMode="numeric" value={value.staffCount} onChange={(event) => set('staffCount', event.target.value)} className="min-h-11" />
        </Field>
        <Field label="Visitors">
          <Input inputMode="numeric" value={value.visitorCount} onChange={(event) => set('visitorCount', event.target.value)} className="min-h-11" />
        </Field>
      </div>
      <Button type="submit" disabled={pending} className="min-h-11">{pending ? 'Saving…' : submitLabel}</Button>
    </form>
  )
}
