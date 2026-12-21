import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { Input } from '../../components/ui/input'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetch, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { ClientRecord, ProjectRecord } from '../../lib/types'
import { ErrorText, Field, Notice } from '../operations/fields'
import { projectSchema } from '../operations/schemas'

const statuses = ['DRAFT', 'ACTIVE', 'ON_HOLD', 'COMPLETED', 'CLOSED', 'CANCELLED']

export function ProjectsPage() {
  const { hasPermission } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const canWrite = hasPermission('projects:write')
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('')
  const [form, setForm] = useState({
    projectNumber: '',
    name: '',
    description: '',
    clientId: '',
    status: 'ACTIVE',
    plannedStartDate: '',
    plannedCompletionDate: '',
  })
  const [error, setError] = useState<string | null>(null)
  const projects = useQuery({
    queryKey: ['projects', search, status],
    queryFn: () => apiFetchPage<ProjectRecord[]>(`/projects?page=0&size=50&q=${encodeURIComponent(search)}${status ? `&status=${status}` : ''}`),
  })
  const clients = useQuery({
    queryKey: ['clients', 'picker'],
    queryFn: () => apiFetchPage<ClientRecord[]>('/clients?page=0&size=100&status=ACTIVE'),
    enabled: canWrite,
  })
  const create = useMutation({
    mutationFn: () => apiFetch<ProjectRecord>('/projects', {
      method: 'POST',
      body: JSON.stringify({
        ...form,
        plannedStartDate: form.plannedStartDate || null,
        plannedCompletionDate: form.plannedCompletionDate || null,
      }),
    }),
    onSuccess: () => {
      toast.push('Project created')
      setForm({ ...form, projectNumber: '', name: '', description: '' })
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['projects'] })
    },
    onError: (reason: Error) => setError(reason.message),
  })

  function submit() {
    const parsed = projectSchema.safeParse(form)
    if (!parsed.success) {
      setError(parsed.error.issues[0]?.message ?? 'Check the project details')
      return
    }
    create.mutate()
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-brand-text">Projects</h1>
        <p className="mt-1 text-sm text-slate-600">Jobs you are assigned to. Owners and admins can see every project in the company.</p>
      </div>
      <div className="grid gap-3 md:grid-cols-[1fr_180px]">
        <Input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Search number, name, or client" aria-label="Search projects" />
        <select className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={status} onChange={(event) => setStatus(event.target.value)} aria-label="Filter project status">
          <option value="">All statuses</option>
          {statuses.map((item) => <option key={item} value={item}>{item.replace('_', ' ')}</option>)}
        </select>
      </div>
      {canWrite && (
        <Card className="space-y-4">
          <h2 className="font-medium">New project</h2>
          <div className="grid gap-4 md:grid-cols-2">
            <Field label="Project number"><Input value={form.projectNumber} onChange={(event) => setForm({ ...form, projectNumber: event.target.value })} /></Field>
            <Field label="Name"><Input value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} /></Field>
            <Field label="Client">
              <select className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={form.clientId} onChange={(event) => setForm({ ...form, clientId: event.target.value })}>
                <option value="">Choose a client</option>
                {clients.data?.data.map((client) => <option key={client.id} value={client.id}>{client.displayName}</option>)}
              </select>
            </Field>
            <Field label="Status">
              <select className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={form.status} onChange={(event) => setForm({ ...form, status: event.target.value })}>
                {statuses.map((item) => <option key={item} value={item}>{item.replace('_', ' ')}</option>)}
              </select>
            </Field>
            <Field label="Planned start"><Input type="date" value={form.plannedStartDate} onChange={(event) => setForm({ ...form, plannedStartDate: event.target.value })} /></Field>
            <Field label="Planned completion"><Input type="date" value={form.plannedCompletionDate} onChange={(event) => setForm({ ...form, plannedCompletionDate: event.target.value })} /></Field>
            <div className="md:col-span-2">
              <Field label="Description"><Input value={form.description} onChange={(event) => setForm({ ...form, description: event.target.value })} /></Field>
            </div>
          </div>
          {error && <ErrorText>{error}</ErrorText>}
          <Button onClick={submit} disabled={create.isPending}>{create.isPending ? 'Saving…' : 'Create project'}</Button>
        </Card>
      )}
      {projects.isLoading && <Notice>Loading projects…</Notice>}
      {projects.isError && <ErrorText>{projects.error instanceof ApiClientError ? projects.error.message : 'Unable to load projects'}</ErrorText>}
      {projects.data && projects.data.data.length === 0 && <Notice>No projects match this search. Assignments control which jobs appear here.</Notice>}
      <div className="grid gap-3">
        {projects.data?.data.map((project) => (
          <Card key={project.id}>
            <div className="flex flex-col gap-2 sm:flex-row sm:items-start sm:justify-between">
              <div>
                <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{project.projectNumber}</p>
                <h2 className="font-medium"><Link className="hover:underline" to={`/app/projects/${project.id}`}>{project.name}</Link></h2>
                <p className="text-sm text-slate-600">{project.clientName} · {project.managerName}</p>
              </div>
              <span className="text-xs font-medium uppercase tracking-wide text-slate-500">{project.status.replace('_', ' ')}</span>
            </div>
          </Card>
        ))}
      </div>
    </div>
  )
}
