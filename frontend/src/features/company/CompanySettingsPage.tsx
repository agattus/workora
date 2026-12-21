import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useMemo, useState } from 'react'
import { useForm } from 'react-hook-form'
import { useBlocker } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { ConfirmDialog } from '../../components/ui/confirm-dialog'
import { Input } from '../../components/ui/input'
import { Label } from '../../components/ui/label'
import { useToast } from '../../components/Toast'
import { apiFetch, apiFetchBlob, apiUpload, ApiClientError } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { Company } from '../../lib/types'
import { companyFormSchema, CURRENCIES, DATE_FORMATS, LANGUAGES, TIMEZONES, type CompanyFormValues } from './companyForm'

const selectClass = 'w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm text-brand-text shadow-sm disabled:bg-slate-50'

function valuesFromCompany(company: Company): CompanyFormValues {
  return {
    legalName: company.legalName,
    displayName: company.displayName,
    addressLine1: company.addressLine1 ?? '',
    addressLine2: company.addressLine2 ?? '',
    city: company.city ?? '',
    state: company.state ?? '',
    postalCode: company.postalCode ?? '',
    country: company.country ?? '',
    phone: company.phone ?? '',
    email: company.email ?? '',
    website: company.website ?? '',
    taxRegistrationNumber: company.taxRegistrationNumber ?? '',
    businessType: company.businessType ?? '',
    financialYearStartMonth: company.financialYearStartMonth,
    currency: company.currency,
    dateFormat: company.dateFormat as CompanyFormValues['dateFormat'],
    language: company.language as CompanyFormValues['language'],
    timezone: company.timezone,
  }
}

export function CompanySettingsPage() {
  const { hasPermission } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [logoUrl, setLogoUrl] = useState<string | null>(null)
  const [previewUrl, setPreviewUrl] = useState<string | null>(null)
  const [pendingFile, setPendingFile] = useState<File | null>(null)
  const [uploadProgress, setUploadProgress] = useState<number | null>(null)
  const [uploadError, setUploadError] = useState<string | null>(null)
  const [confirmRemove, setConfirmRemove] = useState(false)
  const [removing, setRemoving] = useState(false)
  const company = useQuery({ queryKey: ['company'], queryFn: () => apiFetch<Company>('/company') })
  const form = useForm<CompanyFormValues>({ resolver: zodResolver(companyFormSchema) })
  const canWrite = hasPermission('company:write')
  const dirty = form.formState.isDirty || pendingFile !== null
  const blocker = useBlocker(dirty && canWrite)

  useEffect(() => {
    if (company.data) {
      form.reset(valuesFromCompany(company.data))
    }
  }, [company.data, form])

  useEffect(() => {
    if (!company.data?.hasLogo) {
      setLogoUrl((current) => {
        if (current) URL.revokeObjectURL(current)
        return null
      })
      return
    }
    let active = true
    let objectUrl: string | null = null
    apiFetchBlob('/company/logo').then((blob) => {
      if (!active) return
      objectUrl = URL.createObjectURL(blob)
      setLogoUrl(objectUrl)
    }).catch(() => {
      if (active) setLogoUrl(null)
    })
    return () => {
      active = false
      if (objectUrl) URL.revokeObjectURL(objectUrl)
    }
  }, [company.data?.hasLogo, company.data?.updatedAt])

  useEffect(() => {
    return () => {
      if (previewUrl) URL.revokeObjectURL(previewUrl)
    }
  }, [previewUrl])

  useEffect(() => {
    function onBeforeUnload(event: BeforeUnloadEvent) {
      if (!dirty || !canWrite) return
      event.preventDefault()
      event.returnValue = ''
    }
    window.addEventListener('beforeunload', onBeforeUnload)
    return () => window.removeEventListener('beforeunload', onBeforeUnload)
  }, [dirty, canWrite])

  const save = useMutation({
    mutationFn: (values: CompanyFormValues) =>
      apiFetch<Company>('/company', {
        method: 'PUT',
        body: JSON.stringify({ ...values, settings: company.data?.settings ?? {}, version: company.data?.version }),
      }),
    onSuccess: (data) => {
      toast.push('Company profile saved')
      form.reset(valuesFromCompany(data))
      queryClient.invalidateQueries({ queryKey: ['company'] })
      queryClient.invalidateQueries({ queryKey: ['overview'] })
    },
    onError: (error: Error) => {
      if (error instanceof ApiClientError) {
        for (const field of error.fields) {
          form.setError(field.field as keyof CompanyFormValues, { message: field.message })
        }
      }
      toast.push(error.message, 'error')
    },
  })

  const currencyOptions = useMemo(() => {
    const current = company.data?.currency
    return current && !CURRENCIES.includes(current as typeof CURRENCIES[number]) ? [current, ...CURRENCIES] : [...CURRENCIES]
  }, [company.data?.currency])

  const timezoneOptions = useMemo(() => {
    const current = company.data?.timezone
    return current && !TIMEZONES.includes(current as typeof TIMEZONES[number]) ? [current, ...TIMEZONES] : [...TIMEZONES]
  }, [company.data?.timezone])

  function resetForm() {
    if (company.data) form.reset(valuesFromCompany(company.data))
    if (previewUrl) URL.revokeObjectURL(previewUrl)
    setPreviewUrl(null)
    setPendingFile(null)
    setUploadError(null)
    setUploadProgress(null)
  }

  async function uploadPendingLogo() {
    if (!pendingFile) return
    setUploadError(null)
    setUploadProgress(0)
    const body = new FormData()
    body.append('file', pendingFile)
    try {
      await apiUpload<Company>('/company/logo', body, setUploadProgress)
      toast.push('Logo updated')
      if (previewUrl) URL.revokeObjectURL(previewUrl)
      setPreviewUrl(null)
      setPendingFile(null)
      queryClient.invalidateQueries({ queryKey: ['company'] })
      queryClient.invalidateQueries({ queryKey: ['overview'] })
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Logo upload failed'
      setUploadError(message)
      toast.push(message, 'error')
    } finally {
      setUploadProgress(null)
    }
  }

  if (company.isLoading) return <div className="h-40 animate-pulse rounded-2xl bg-white" aria-busy="true" />
  if (company.isError || !company.data) return <Card>Unable to load company settings. Refresh the page to try again.</Card>

  const shownLogo = previewUrl ?? logoUrl

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-semibold">Company settings</h1>
      {!canWrite && (
        <Card>
          <p className="text-sm text-slate-600">You can view this company profile. Ask an owner or admin if you need permission to edit it.</p>
        </Card>
      )}
      <Card>
        <div className="flex flex-wrap items-center gap-4">
          {shownLogo ? <img src={shownLogo} alt="Company logo" className="h-16 w-16 rounded-lg object-cover" /> : <div className="flex h-16 w-16 items-center justify-center rounded-lg bg-slate-100 text-xs text-slate-500">No logo</div>}
          {canWrite && (
            <div className="space-y-2">
              <label className="text-sm font-medium text-brand-blue">
                Choose logo
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  className="sr-only"
                  onChange={(event) => {
                    const file = event.target.files?.[0]
                    event.target.value = ''
                    if (!file) return
                    if (previewUrl) URL.revokeObjectURL(previewUrl)
                    setPendingFile(file)
                    setPreviewUrl(URL.createObjectURL(file))
                    setUploadError(null)
                  }}
                />
              </label>
              {pendingFile && <p className="text-xs text-slate-500">Preview ready: {pendingFile.name}</p>}
              {uploadProgress !== null && <p className="text-xs text-slate-500">Uploading… {uploadProgress}%</p>}
              {uploadError && <p className="text-sm text-red-600">{uploadError}</p>}
              <div className="flex flex-wrap gap-2">
                {pendingFile && (
                  <Button type="button" onClick={uploadPendingLogo} disabled={uploadProgress !== null}>
                    {uploadProgress !== null ? 'Uploading…' : 'Upload logo'}
                  </Button>
                )}
                {company.data.hasLogo && (
                  <Button type="button" variant="secondary" onClick={() => setConfirmRemove(true)}>Remove logo</Button>
                )}
              </div>
            </div>
          )}
        </div>
      </Card>
      <Card>
        <form className="grid gap-4 md:grid-cols-2" onSubmit={form.handleSubmit((values) => save.mutate(values))}>
          {([
            ['legalName', 'Legal name', true],
            ['displayName', 'Display name', true],
            ['addressLine1', 'Address line 1', false],
            ['addressLine2', 'Address line 2', false],
            ['city', 'City', false],
            ['state', 'State', false],
            ['postalCode', 'Postal code', false],
            ['country', 'Country', false],
            ['phone', 'Phone', false],
            ['email', 'Email', false],
            ['website', 'Website', false],
            ['taxRegistrationNumber', 'Tax registration', false],
            ['businessType', 'Business type', false],
          ] as const).map(([name, label, required]) => (
            <div key={name}>
              <Label htmlFor={name}>
                {label} {required ? <span className="text-red-600">*</span> : <span className="font-normal text-slate-400">(optional)</span>}
              </Label>
              <Input id={name} disabled={!canWrite} aria-invalid={Boolean(form.formState.errors[name])} {...form.register(name)} />
              {form.formState.errors[name] && (
                <p className="mt-1 text-sm text-red-600">{form.formState.errors[name]?.message}</p>
              )}
            </div>
          ))}
          <div>
            <Label htmlFor="currency">Currency <span className="text-red-600">*</span></Label>
            <select id="currency" className={selectClass} disabled={!canWrite} {...form.register('currency')}>
              {currencyOptions.map((item) => <option key={item} value={item}>{item}</option>)}
            </select>
            {form.formState.errors.currency && <p className="mt-1 text-sm text-red-600">{form.formState.errors.currency.message}</p>}
          </div>
          <div>
            <Label htmlFor="dateFormat">Date format <span className="text-red-600">*</span></Label>
            <select id="dateFormat" className={selectClass} disabled={!canWrite} {...form.register('dateFormat')}>
              {DATE_FORMATS.map((item) => <option key={item} value={item}>{item}</option>)}
            </select>
            {form.formState.errors.dateFormat && <p className="mt-1 text-sm text-red-600">{form.formState.errors.dateFormat.message}</p>}
          </div>
          <div>
            <Label htmlFor="language">Language <span className="text-red-600">*</span></Label>
            <select id="language" className={selectClass} disabled={!canWrite} {...form.register('language')}>
              {LANGUAGES.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
            </select>
            {form.formState.errors.language && <p className="mt-1 text-sm text-red-600">{form.formState.errors.language.message}</p>}
          </div>
          <div>
            <Label htmlFor="timezone">Timezone <span className="text-red-600">*</span></Label>
            <select id="timezone" className={selectClass} disabled={!canWrite} {...form.register('timezone')}>
              {timezoneOptions.map((item) => <option key={item} value={item}>{item}</option>)}
            </select>
            {form.formState.errors.timezone && <p className="mt-1 text-sm text-red-600">{form.formState.errors.timezone.message}</p>}
          </div>
          <div>
            <Label htmlFor="financialYearStartMonth">Financial year start month <span className="text-red-600">*</span></Label>
            <Input id="financialYearStartMonth" type="number" min={1} max={12} disabled={!canWrite} {...form.register('financialYearStartMonth')} />
            {form.formState.errors.financialYearStartMonth && (
              <p className="mt-1 text-sm text-red-600">{form.formState.errors.financialYearStartMonth.message}</p>
            )}
          </div>
          {save.isError && (
            <p className="md:col-span-2 text-sm text-red-600">{save.error.message}</p>
          )}
          {canWrite && (
            <div className="flex flex-wrap gap-2 md:col-span-2">
              <Button type="submit" disabled={save.isPending}>{save.isPending ? 'Saving…' : 'Save company profile'}</Button>
              <Button type="button" variant="secondary" onClick={resetForm}>Reset</Button>
              <Button type="button" variant="ghost" onClick={resetForm}>Cancel</Button>
            </div>
          )}
        </form>
      </Card>
      <ConfirmDialog
        open={confirmRemove}
        title="Remove company logo?"
        description="The current logo will be deleted from this company profile."
        confirmLabel="Remove logo"
        busy={removing}
        onCancel={() => setConfirmRemove(false)}
        onConfirm={async () => {
          setRemoving(true)
          try {
            await apiFetch<Company>('/company/logo', { method: 'DELETE' })
            toast.push('Logo removed')
            setConfirmRemove(false)
            queryClient.invalidateQueries({ queryKey: ['company'] })
            queryClient.invalidateQueries({ queryKey: ['overview'] })
          } catch (error) {
            toast.push(error instanceof Error ? error.message : 'Unable to remove logo', 'error')
          } finally {
            setRemoving(false)
          }
        }}
      />
      <ConfirmDialog
        open={blocker.state === 'blocked'}
        title="Leave without saving?"
        description="You have unsaved company changes. Leave this page and discard them?"
        confirmLabel="Leave"
        tone="danger"
        onCancel={() => blocker.reset?.()}
        onConfirm={() => blocker.proceed?.()}
      />
    </div>
  )
}
