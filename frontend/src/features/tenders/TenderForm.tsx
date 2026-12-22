import { Button } from '../../components/ui/button'
import { Input } from '../../components/ui/input'
import type { TenderType } from '../../lib/types'
import { Field } from '../operations/fields'
import { tenderTypeLabel, tenderTypes } from './tenderDisplay'

export interface TenderFormValue {
  tenderReference: string
  title: string
  description: string
  issuingOrganization: string
  department: string
  location: string
  industry: string
  tenderType: TenderType
  estimatedValue: string
  currency: string
  emdAmount: string
  tenderFee: string
  publicationDate: string
  documentDownloadDeadline: string
  clarificationDeadline: string
  submissionDeadline: string
  openingDate: string
  expectedCompletionPeriod: string
  internalNotes: string
  zone: string
  packageNumber: string
}

export function emptyTenderForm(currency = 'INR'): TenderFormValue {
  return {
    tenderReference: '',
    title: '',
    description: '',
    issuingOrganization: '',
    department: '',
    location: '',
    industry: '',
    tenderType: 'OPEN',
    estimatedValue: '',
    currency,
    emdAmount: '',
    tenderFee: '',
    publicationDate: '',
    documentDownloadDeadline: '',
    clarificationDeadline: '',
    submissionDeadline: '',
    openingDate: '',
    expectedCompletionPeriod: '',
    internalNotes: '',
    zone: '',
    packageNumber: '',
  }
}

export function tenderPayload(form: TenderFormValue, version?: number, baseDetails?: Record<string, unknown>) {
  const details: Record<string, string> = {}
  for (const [key, value] of Object.entries(baseDetails ?? {})) {
    if (typeof value === 'string' || typeof value === 'number' || typeof value === 'boolean') {
      const text = String(value).trim()
      if (text) details[key] = text
    }
  }
  if (form.zone.trim()) details.zone = form.zone.trim()
  else delete details.zone
  if (form.packageNumber.trim()) details.packageNumber = form.packageNumber.trim()
  else delete details.packageNumber
  return {
    tenderReference: form.tenderReference.trim() || null,
    title: form.title.trim(),
    description: form.description.trim() || null,
    issuingOrganization: form.issuingOrganization.trim() || null,
    department: form.department.trim() || null,
    location: form.location.trim() || null,
    industry: form.industry.trim() || null,
    tenderType: form.tenderType,
    estimatedValue: form.estimatedValue.trim() || null,
    currency: form.currency.trim() || null,
    emdAmount: form.emdAmount.trim() || null,
    tenderFee: form.tenderFee.trim() || null,
    publicationDate: form.publicationDate.trim() || null,
    documentDownloadDeadline: form.documentDownloadDeadline.trim() || null,
    clarificationDeadline: form.clarificationDeadline.trim() || null,
    submissionDeadline: form.submissionDeadline.trim() || null,
    openingDate: form.openingDate.trim() || null,
    expectedCompletionPeriod: form.expectedCompletionPeriod.trim() || null,
    internalNotes: form.internalNotes.trim() || null,
    industryDetails: details,
    version,
  }
}

export function TenderForm({
  value,
  onChange,
  onSubmit,
  pending,
  submitLabel,
  locked = false,
}: {
  value: TenderFormValue
  onChange: (value: TenderFormValue) => void
  onSubmit: () => void
  pending: boolean
  submitLabel: string
  locked?: boolean
}) {
  function set<K extends keyof TenderFormValue>(key: K, next: TenderFormValue[K]) {
    onChange({ ...value, [key]: next })
  }

  return (
    <form
      className="grid gap-4 md:grid-cols-2"
      onSubmit={(event) => {
        event.preventDefault()
        onSubmit()
      }}
    >
      <Field label="Tender reference">
        <Input value={value.tenderReference} onChange={(event) => set('tenderReference', event.target.value)} disabled={locked} className="min-h-11" />
      </Field>
      <Field label="Title">
        <Input value={value.title} onChange={(event) => set('title', event.target.value)} disabled={locked} className="min-h-11" required />
      </Field>
      <Field label="Issuing organization">
        <Input value={value.issuingOrganization} onChange={(event) => set('issuingOrganization', event.target.value)} disabled={locked} className="min-h-11" />
      </Field>
      <Field label="Department">
        <Input value={value.department} onChange={(event) => set('department', event.target.value)} disabled={locked} className="min-h-11" />
      </Field>
      <Field label="Location">
        <Input value={value.location} onChange={(event) => set('location', event.target.value)} disabled={locked} className="min-h-11" />
      </Field>
      <Field label="Industry or category">
        <Input value={value.industry} onChange={(event) => set('industry', event.target.value)} disabled={locked} className="min-h-11" placeholder="Construction, railway, electrical…" />
      </Field>
      <Field label="Tender type">
        <select
          className="min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
          value={value.tenderType}
          onChange={(event) => set('tenderType', event.target.value as TenderType)}
          disabled={locked}
          aria-label="Tender type"
        >
          {tenderTypes.map((item) => <option key={item} value={item}>{tenderTypeLabel(item)}</option>)}
        </select>
      </Field>
      <Field label="Currency">
        <Input value={value.currency} onChange={(event) => set('currency', event.target.value)} disabled={locked} className="min-h-11" maxLength={3} />
      </Field>
      <Field label="Estimated value">
        <Input value={value.estimatedValue} onChange={(event) => set('estimatedValue', event.target.value)} disabled={locked} className="min-h-11" inputMode="decimal" />
      </Field>
      <Field label="EMD / bid security">
        <Input value={value.emdAmount} onChange={(event) => set('emdAmount', event.target.value)} disabled={locked} className="min-h-11" inputMode="decimal" />
      </Field>
      <Field label="Tender fee">
        <Input value={value.tenderFee} onChange={(event) => set('tenderFee', event.target.value)} disabled={locked} className="min-h-11" inputMode="decimal" />
      </Field>
      <Field label="Expected completion period">
        <Input value={value.expectedCompletionPeriod} onChange={(event) => set('expectedCompletionPeriod', event.target.value)} disabled={locked} className="min-h-11" placeholder="18 months" />
      </Field>
      <Field label="Publication date">
        <Input type="date" value={value.publicationDate} onChange={(event) => set('publicationDate', event.target.value)} disabled={locked} className="min-h-11" />
      </Field>
      <Field label="Document download deadline">
        <Input type="date" value={value.documentDownloadDeadline} onChange={(event) => set('documentDownloadDeadline', event.target.value)} disabled={locked} className="min-h-11" />
      </Field>
      <Field label="Clarification deadline">
        <Input type="date" value={value.clarificationDeadline} onChange={(event) => set('clarificationDeadline', event.target.value)} disabled={locked} className="min-h-11" />
      </Field>
      <Field label="Submission deadline">
        <Input type="date" value={value.submissionDeadline} onChange={(event) => set('submissionDeadline', event.target.value)} disabled={locked} className="min-h-11" />
      </Field>
      <Field label="Opening date">
        <Input type="date" value={value.openingDate} onChange={(event) => set('openingDate', event.target.value)} disabled={locked} className="min-h-11" />
      </Field>
      <div className="md:col-span-2">
        <Field label="Description">
          <textarea
            className="min-h-28 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm"
            value={value.description}
            onChange={(event) => set('description', event.target.value)}
            disabled={locked}
          />
        </Field>
      </div>
      <div className="md:col-span-2">
        <Field label="Internal notes">
          <textarea
            className="min-h-20 w-full rounded-lg border border-slate-200 px-3 py-2 text-sm"
            value={value.internalNotes}
            onChange={(event) => set('internalNotes', event.target.value)}
            disabled={locked}
          />
        </Field>
      </div>
      <Field label="Zone or region (optional)">
        <Input value={value.zone} onChange={(event) => set('zone', event.target.value)} disabled={locked} className="min-h-11" />
      </Field>
      <Field label="Package number (optional)">
        <Input value={value.packageNumber} onChange={(event) => set('packageNumber', event.target.value)} disabled={locked} className="min-h-11" />
      </Field>
      {!locked && (
        <div className="md:col-span-2">
          <Button type="submit" disabled={pending} className="min-h-11">{pending ? 'Saving…' : submitLabel}</Button>
        </div>
      )}
    </form>
  )
}
