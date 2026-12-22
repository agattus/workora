import { Button } from '../../components/ui/button'
import { Input } from '../../components/ui/input'
import type { EmploymentType, Member, WorkerStatus } from '../../lib/types'
import { Field } from '../operations/fields'
import { employmentTypeLabel, employmentTypes } from './workerDisplay'

export interface WorkerFormValue {
  workerCode: string
  fullName: string
  phone: string
  email: string
  designation: string
  employmentType: EmploymentType
  status: WorkerStatus
  joiningDate: string
  membershipId: string
  notes: string
}

export function emptyWorkerForm(): WorkerFormValue {
  return {
    workerCode: '',
    fullName: '',
    phone: '',
    email: '',
    designation: '',
    employmentType: 'CONTRACTOR',
    status: 'ACTIVE',
    joiningDate: '',
    membershipId: '',
    notes: '',
  }
}

export function workerPayload(form: WorkerFormValue, version?: number) {
  return {
    workerCode: form.workerCode.trim(),
    fullName: form.fullName.trim(),
    phone: form.phone.trim() || null,
    email: form.email.trim() || null,
    designation: form.designation.trim() || null,
    employmentType: form.employmentType,
    status: form.status,
    joiningDate: form.joiningDate.trim() || null,
    membershipId: form.membershipId || null,
    notes: form.notes.trim() || null,
    version,
  }
}

export function WorkerForm({
  value,
  onChange,
  onSubmit,
  pending,
  submitLabel,
  members,
  canLinkMembership,
}: {
  value: WorkerFormValue
  onChange: (value: WorkerFormValue) => void
  onSubmit: () => void
  pending: boolean
  submitLabel: string
  members: Member[]
  canLinkMembership: boolean
}) {
  function set<K extends keyof WorkerFormValue>(key: K, next: WorkerFormValue[K]) {
    onChange({ ...value, [key]: next })
  }

  return (
    <div className="grid gap-4 sm:grid-cols-2">
      <Field label="Worker code"><Input value={value.workerCode} onChange={(event) => set('workerCode', event.target.value)} /></Field>
      <Field label="Name"><Input value={value.fullName} onChange={(event) => set('fullName', event.target.value)} /></Field>
      <Field label="Type">
        <select
          className="min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
          value={value.employmentType}
          onChange={(event) => set('employmentType', event.target.value as EmploymentType)}
          aria-label="Worker type"
        >
          {employmentTypes.map((item) => <option key={item} value={item}>{employmentTypeLabel(item)}</option>)}
        </select>
      </Field>
      <Field label="Designation"><Input value={value.designation} onChange={(event) => set('designation', event.target.value)} /></Field>
      <Field label="Phone"><Input value={value.phone} onChange={(event) => set('phone', event.target.value)} inputMode="tel" /></Field>
      <Field label="Email"><Input value={value.email} onChange={(event) => set('email', event.target.value)} inputMode="email" /></Field>
      <Field label="Joining date"><Input type="date" value={value.joiningDate} onChange={(event) => set('joiningDate', event.target.value)} /></Field>
      {canLinkMembership && (
        <Field label="Linked login">
          <select
            className="min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
            value={value.membershipId}
            onChange={(event) => set('membershipId', event.target.value)}
            aria-label="Linked login"
          >
            <option value="">No linked login</option>
            {members.map((member) => (
              <option key={member.membershipId} value={member.membershipId}>
                {member.fullName} · {member.email}
              </option>
            ))}
          </select>
        </Field>
      )}
      <div className="sm:col-span-2">
        <Field label="Notes"><Input value={value.notes} onChange={(event) => set('notes', event.target.value)} /></Field>
      </div>
      {canLinkMembership && (
        <p className="sm:col-span-2 text-sm text-slate-600">
          A linked login is an existing Workora account. Creating a worker does not invite anyone or create a login.
        </p>
      )}
      <div className="sm:col-span-2">
        <Button className="min-h-11 w-full sm:w-auto" onClick={onSubmit} disabled={pending}>{pending ? 'Saving…' : submitLabel}</Button>
      </div>
    </div>
  )
}
