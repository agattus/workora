import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { Input } from '../../components/ui/input'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetch, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { ClientRecord } from '../../lib/types'
import { ErrorText, Field, Notice } from '../operations/fields'
import { clientSchema } from '../operations/schemas'

const empty = {
  displayName: '',
  contactName: '',
  email: '',
  phone: '',
  billingLine1: '',
  billingCity: '',
  billingCountry: '',
  status: 'ACTIVE' as const,
}

export function ClientsPage() {
  const { hasPermission } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const canWrite = hasPermission('projects:write')
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [form, setForm] = useState(empty)
  const [error, setError] = useState<string | null>(null)
  const [editing, setEditing] = useState<ClientRecord | null>(null)
  const clients = useQuery({
    queryKey: ['clients', search, status],
    queryFn: () => apiFetchPage<ClientRecord[]>(`/clients?page=0&size=50&q=${encodeURIComponent(search)}${status ? `&status=${status}` : ''}`),
  })
  const update = useMutation({
    mutationFn: (client: ClientRecord) => apiFetch<ClientRecord>(`/clients/${client.id}`, {
      method: 'PATCH',
      body: JSON.stringify({ ...client, displayName: client.displayName }),
    }),
    onSuccess: () => {
      toast.push('Client updated')
      setEditing(null)
      queryClient.invalidateQueries({ queryKey: ['clients'] })
    },
    onError: (reason: Error) => setError(reason.message),
  })
  const create = useMutation({
    mutationFn: () => apiFetch<ClientRecord>('/clients', { method: 'POST', body: JSON.stringify(form) }),
    onSuccess: () => {
      toast.push('Client created')
      setForm(empty)
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['clients'] })
    },
    onError: (reason: Error) => setError(reason.message),
  })

  function submit() {
    const parsed = clientSchema.safeParse(form)
    if (!parsed.success) {
      setError(parsed.error.issues[0]?.message ?? 'Check the client details')
      return
    }
    create.mutate()
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-brand-text">Clients</h1>
        <p className="mt-1 text-sm text-slate-600">Customers and billing contacts for your projects.</p>
      </div>
      <div className="grid gap-3 md:grid-cols-[1fr_180px]">
        <Input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Search name, contact, or email" aria-label="Search clients" />
        <select className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={status} onChange={(event) => setStatus(event.target.value)} aria-label="Filter client status">
          <option value="">All statuses</option>
          <option value="ACTIVE">Active</option>
          <option value="INACTIVE">Inactive</option>
        </select>
      </div>
      {canWrite && (
        <Card className="space-y-4">
          <h2 className="font-medium">New client</h2>
          <div className="grid gap-4 md:grid-cols-2">
            <Field label="Name"><Input value={form.displayName} onChange={(event) => setForm({ ...form, displayName: event.target.value })} /></Field>
            <Field label="Contact"><Input value={form.contactName} onChange={(event) => setForm({ ...form, contactName: event.target.value })} /></Field>
            <Field label="Email"><Input value={form.email} onChange={(event) => setForm({ ...form, email: event.target.value })} /></Field>
            <Field label="Phone"><Input value={form.phone} onChange={(event) => setForm({ ...form, phone: event.target.value })} /></Field>
            <Field label="Billing address"><Input value={form.billingLine1} onChange={(event) => setForm({ ...form, billingLine1: event.target.value })} /></Field>
            <Field label="City"><Input value={form.billingCity} onChange={(event) => setForm({ ...form, billingCity: event.target.value })} /></Field>
            <Field label="Country"><Input value={form.billingCountry} onChange={(event) => setForm({ ...form, billingCountry: event.target.value })} /></Field>
          </div>
          {error && <ErrorText>{error}</ErrorText>}
          <Button onClick={submit} disabled={create.isPending}>{create.isPending ? 'Saving…' : 'Create client'}</Button>
        </Card>
      )}
      {editing && canWrite && (
        <Card className="space-y-4">
          <h2 className="font-medium">Edit {editing.displayName}</h2>
          <div className="grid gap-4 md:grid-cols-2">
            <Field label="Name"><Input value={editing.displayName} onChange={(event) => setEditing({ ...editing, displayName: event.target.value })} /></Field>
            <Field label="Contact"><Input value={editing.contactName ?? ''} onChange={(event) => setEditing({ ...editing, contactName: event.target.value })} /></Field>
            <Field label="Email"><Input value={editing.email ?? ''} onChange={(event) => setEditing({ ...editing, email: event.target.value })} /></Field>
            <Field label="Phone"><Input value={editing.phone ?? ''} onChange={(event) => setEditing({ ...editing, phone: event.target.value })} /></Field>
            <Field label="Billing address"><Input value={editing.billingLine1 ?? ''} onChange={(event) => setEditing({ ...editing, billingLine1: event.target.value })} /></Field>
            <Field label="City"><Input value={editing.billingCity ?? ''} onChange={(event) => setEditing({ ...editing, billingCity: event.target.value })} /></Field>
          </div>
          <div className="flex gap-2">
            <Button onClick={() => update.mutate(editing)} disabled={update.isPending}>{update.isPending ? 'Saving…' : 'Save client'}</Button>
            <Button variant="secondary" onClick={() => setEditing(null)}>Cancel</Button>
          </div>
        </Card>
      )}
      {clients.isLoading && <Notice>Loading clients…</Notice>}
      {clients.isError && <ErrorText>{clients.error instanceof ApiClientError ? clients.error.message : 'Unable to load clients'}</ErrorText>}
      {clients.data && clients.data.data.length === 0 && <Notice>No clients match this search.</Notice>}
      <div className="grid gap-3">
        {clients.data?.data.map((client) => (
          <Card key={client.id} className="flex flex-col gap-1 sm:flex-row sm:items-start sm:justify-between">
            <div>
              <h2 className="font-medium">{client.displayName}</h2>
              <p className="text-sm text-slate-600">{[client.contactName, client.email, client.phone].filter(Boolean).join(' · ') || 'No contact details'}</p>
              <p className="text-sm text-slate-600">{[client.billingLine1, client.billingCity, client.billingCountry].filter(Boolean).join(', ') || 'No billing address'}</p>
            </div>
            <div className="flex items-center gap-3">
              <span className="text-xs font-medium uppercase tracking-wide text-slate-500">{client.status}</span>
              {canWrite && <Button variant="secondary" onClick={() => setEditing(client)}>Edit</Button>}
            </div>
          </Card>
        ))}
      </div>
    </div>
  )
}
