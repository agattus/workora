import { Button } from '../../components/ui/button'
import { Input } from '../../components/ui/input'
import type { SiteStatus } from '../../lib/types'
import { Field } from '../operations/fields'

const statuses: SiteStatus[] = ['PLANNED', 'ACTIVE', 'ON_HOLD', 'COMPLETED', 'CANCELLED']

export interface SiteFormValue {
  name: string
  siteCode: string
  description: string
  addressLine1: string
  city: string
  country: string
  locationLabel: string
  latitude: string
  longitude: string
  status: SiteStatus
  startDate: string
  expectedCompletionDate: string
}

export function emptySiteForm(): SiteFormValue {
  return {
    name: '',
    siteCode: '',
    description: '',
    addressLine1: '',
    city: '',
    country: '',
    locationLabel: '',
    latitude: '',
    longitude: '',
    status: 'PLANNED',
    startDate: '',
    expectedCompletionDate: '',
  }
}

export function SiteForm({
  value,
  onChange,
  onSubmit,
  pending,
  submitLabel,
}: {
  value: SiteFormValue
  onChange: (value: SiteFormValue) => void
  onSubmit: () => void
  pending: boolean
  submitLabel: string
}) {
  function set<K extends keyof SiteFormValue>(key: K, next: SiteFormValue[K]) {
    onChange({ ...value, [key]: next })
  }

  return (
    <div className="grid gap-4 sm:grid-cols-2">
      <Field label="Site name"><Input value={value.name} onChange={(event) => set('name', event.target.value)} /></Field>
      <Field label="Site code"><Input value={value.siteCode} onChange={(event) => set('siteCode', event.target.value)} /></Field>
      <Field label="Status">
        <select className="min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={value.status} onChange={(event) => set('status', event.target.value as SiteStatus)} aria-label="Site status">
          {statuses.map((item) => <option key={item} value={item}>{item.replace('_', ' ')}</option>)}
        </select>
      </Field>
      <Field label="Location label"><Input value={value.locationLabel} onChange={(event) => set('locationLabel', event.target.value)} placeholder="km 12, near station" /></Field>
      <Field label="Start date"><Input type="date" value={value.startDate} onChange={(event) => set('startDate', event.target.value)} /></Field>
      <Field label="Expected completion"><Input type="date" value={value.expectedCompletionDate} onChange={(event) => set('expectedCompletionDate', event.target.value)} /></Field>
      <Field label="Address"><Input value={value.addressLine1} onChange={(event) => set('addressLine1', event.target.value)} /></Field>
      <Field label="City"><Input value={value.city} onChange={(event) => set('city', event.target.value)} /></Field>
      <Field label="Country"><Input value={value.country} onChange={(event) => set('country', event.target.value)} /></Field>
      <Field label="Latitude"><Input value={value.latitude} onChange={(event) => set('latitude', event.target.value)} inputMode="decimal" /></Field>
      <Field label="Longitude"><Input value={value.longitude} onChange={(event) => set('longitude', event.target.value)} inputMode="decimal" /></Field>
      <div className="sm:col-span-2">
        <Field label="Description"><Input value={value.description} onChange={(event) => set('description', event.target.value)} /></Field>
      </div>
      <div className="sm:col-span-2">
        <Button className="min-h-11 w-full sm:w-auto" onClick={onSubmit} disabled={pending}>{pending ? 'Saving…' : submitLabel}</Button>
      </div>
    </div>
  )
}

export function sitePayload(form: SiteFormValue, version?: number) {
  return {
    name: form.name,
    siteCode: form.siteCode,
    description: form.description || null,
    addressLine1: form.addressLine1 || null,
    city: form.city || null,
    country: form.country || null,
    locationLabel: form.locationLabel || null,
    latitude: form.latitude.trim() ? Number(form.latitude) : null,
    longitude: form.longitude.trim() ? Number(form.longitude) : null,
    status: form.status,
    startDate: form.startDate || null,
    expectedCompletionDate: form.expectedCompletionDate || null,
    version,
  }
}
