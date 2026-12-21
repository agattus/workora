import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { Input } from '../../components/ui/input'
import { Label } from '../../components/ui/label'
import { useToast } from '../../components/Toast'
import { apiFetch, apiFetchBlob } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { Company } from '../../lib/types'

const schema = z.object({
  legalName: z.string().min(2, 'Legal name must be at least 2 characters'),
  displayName: z.string().min(2, 'Display name must be at least 2 characters'),
  addressLine1: z.string().optional(),
  addressLine2: z.string().optional(),
  city: z.string().optional(),
  state: z.string().optional(),
  postalCode: z.string().optional(),
  country: z.string().optional(),
  phone: z.string().optional(),
  email: z.string().email('Enter a valid email').or(z.literal('')),
  website: z.string().optional(),
  taxRegistrationNumber: z.string().optional(),
  businessType: z.string().optional(),
  financialYearStartMonth: z.coerce.number().min(1, 'Choose a month from 1 to 12').max(12, 'Choose a month from 1 to 12'),
  currency: z.string().length(3, 'Use a 3-letter currency code'),
  dateFormat: z.string().min(1, 'Date format is required'),
  language: z.string().min(1, 'Language is required'),
  timezone: z.string().min(1, 'Timezone is required'),
})

type FormValues = z.infer<typeof schema>

export function CompanySettingsPage() {
  const { hasPermission } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [logoUrl, setLogoUrl] = useState<string | null>(null)
  const company = useQuery({ queryKey: ['company'], queryFn: () => apiFetch<Company>('/company') })
  const form = useForm<FormValues>({ resolver: zodResolver(schema) })
  const canWrite = hasPermission('company:write')

  useEffect(() => {
    if (company.data) {
      form.reset({
        legalName: company.data.legalName,
        displayName: company.data.displayName,
        addressLine1: company.data.addressLine1 ?? '',
        addressLine2: company.data.addressLine2 ?? '',
        city: company.data.city ?? '',
        state: company.data.state ?? '',
        postalCode: company.data.postalCode ?? '',
        country: company.data.country ?? '',
        phone: company.data.phone ?? '',
        email: company.data.email ?? '',
        website: company.data.website ?? '',
        taxRegistrationNumber: company.data.taxRegistrationNumber ?? '',
        businessType: company.data.businessType ?? '',
        financialYearStartMonth: company.data.financialYearStartMonth,
        currency: company.data.currency,
        dateFormat: company.data.dateFormat,
        language: company.data.language,
        timezone: company.data.timezone,
      })
    }
  }, [company.data, form])

  useEffect(() => {
    if (!company.data?.hasLogo) {
      setLogoUrl(null)
      return
    }
    let active = true
    apiFetchBlob('/company/logo').then((blob) => {
      if (active) setLogoUrl(URL.createObjectURL(blob))
    }).catch(() => setLogoUrl(null))
    return () => {
      active = false
    }
  }, [company.data?.hasLogo, company.data?.updatedAt])

  const save = useMutation({
    mutationFn: (values: FormValues) =>
      apiFetch<Company>('/company', {
        method: 'PUT',
        body: JSON.stringify({ ...values, settings: company.data?.settings ?? {}, version: company.data?.version }),
      }),
    onSuccess: () => {
      toast.push('Company profile saved')
      queryClient.invalidateQueries({ queryKey: ['company'] })
      queryClient.invalidateQueries({ queryKey: ['overview'] })
    },
    onError: (error: Error) => toast.push(error.message, 'error'),
  })

  if (company.isLoading) return <div className="h-40 animate-pulse rounded-2xl bg-white" aria-busy="true" />
  if (company.isError || !company.data) return <Card>Unable to load company settings. Refresh the page to try again.</Card>

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-semibold">Company settings</h1>
      <Card>
        <div className="flex items-center gap-4">
          {logoUrl ? <img src={logoUrl} alt="Company logo" className="h-16 w-16 rounded-lg object-cover" /> : <div className="flex h-16 w-16 items-center justify-center rounded-lg bg-slate-100 text-xs text-slate-500">No logo</div>}
          {canWrite && (
            <label className="text-sm font-medium text-brand-blue">
              Upload logo
              <input
                type="file"
                accept="image/png,image/jpeg,image/webp"
                className="sr-only"
                onChange={async (event) => {
                  const file = event.target.files?.[0]
                  if (!file) return
                  const body = new FormData()
                  body.append('file', file)
                  try {
                    await apiFetch<Company>('/company/logo', { method: 'POST', body })
                    toast.push('Logo updated')
                    queryClient.invalidateQueries({ queryKey: ['company'] })
                    queryClient.invalidateQueries({ queryKey: ['overview'] })
                  } catch (error) {
                    toast.push(error instanceof Error ? error.message : 'Logo upload failed', 'error')
                  }
                }}
              />
            </label>
          )}
        </div>
      </Card>
      <Card>
        <form className="grid gap-4 md:grid-cols-2" onSubmit={form.handleSubmit((values) => save.mutate(values))}>
          {([
            ['legalName', 'Legal name'],
            ['displayName', 'Display name'],
            ['addressLine1', 'Address line 1'],
            ['addressLine2', 'Address line 2'],
            ['city', 'City'],
            ['state', 'State'],
            ['postalCode', 'Postal code'],
            ['country', 'Country'],
            ['phone', 'Phone'],
            ['email', 'Email'],
            ['website', 'Website'],
            ['taxRegistrationNumber', 'Tax registration'],
            ['businessType', 'Business type'],
            ['currency', 'Currency'],
            ['dateFormat', 'Date format'],
            ['language', 'Language'],
            ['timezone', 'Timezone'],
          ] as const).map(([name, label]) => (
            <div key={name}>
              <Label htmlFor={name}>{label}</Label>
              <Input id={name} disabled={!canWrite} aria-invalid={Boolean(form.formState.errors[name])} {...form.register(name)} />
              {form.formState.errors[name] && (
                <p className="mt-1 text-sm text-red-600">{form.formState.errors[name]?.message}</p>
              )}
            </div>
          ))}
          <div>
            <Label htmlFor="financialYearStartMonth">Financial year start month</Label>
            <Input id="financialYearStartMonth" type="number" min={1} max={12} disabled={!canWrite} {...form.register('financialYearStartMonth')} />
            {form.formState.errors.financialYearStartMonth && (
              <p className="mt-1 text-sm text-red-600">{form.formState.errors.financialYearStartMonth.message}</p>
            )}
          </div>
          {save.isError && (
            <p className="md:col-span-2 text-sm text-red-600">{save.error.message}</p>
          )}
          {canWrite && (
            <div className="md:col-span-2">
              <Button type="submit" disabled={save.isPending}>{save.isPending ? 'Saving…' : 'Save company profile'}</Button>
            </div>
          )}
        </form>
      </Card>
    </div>
  )
}
