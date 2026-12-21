import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { Input } from '../../components/ui/input'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetch, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { ContractRecord, Member, ProjectMemberRecord, ProjectRecord, SiteRecord } from '../../lib/types'
import { DocumentPanel } from '../documents/DocumentPanel'
import { ContractDateLine } from '../operations/ContractDateLine'
import { ErrorText, Field, Notice } from '../operations/fields'
import { contractSchema, siteSchema } from '../operations/schemas'
import { emptySiteForm, SiteForm, sitePayload } from '../sites/SiteForm'
import { formatSiteDates, supervisorNames } from '../sites/siteDisplay'

export function ProjectDetailPage() {
  const { projectId = '' } = useParams()
  const { hasPermission } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const canWrite = hasPermission('projects:write')
  const canReadContracts = hasPermission('contracts:read')
  const canWriteContracts = hasPermission('contracts:write')
  const canReadDocuments = hasPermission('documents:read')
  const canReadSites = hasPermission('sites:read')
  const canCreateSites = hasPermission('sites:create')
  const [membershipId, setMembershipId] = useState('')
  const [assignment, setAssignment] = useState('MEMBER')
  const [contract, setContract] = useState({
    contractNumber: '',
    contractType: 'Item rate',
    currency: 'INR',
    originalValue: '',
    awardDate: '',
    commencementDate: '',
    completionDate: '',
    status: 'DRAFT',
  })
  const [error, setError] = useState<string | null>(null)
  const [name, setName] = useState('')
  const [siteForm, setSiteForm] = useState(emptySiteForm())
  const project = useQuery({
    queryKey: ['project', projectId],
    queryFn: () => apiFetch<ProjectRecord>(`/projects/${projectId}`),
  })
  const members = useQuery({
    queryKey: ['project-members', projectId],
    queryFn: () => apiFetch<ProjectMemberRecord[]>(`/projects/${projectId}/members`),
    enabled: project.isSuccess,
  })
  const contracts = useQuery({
    queryKey: ['contracts', projectId],
    queryFn: () => apiFetchPage<ContractRecord[]>(`/contracts?projectId=${projectId}&size=50`),
    enabled: canReadContracts && project.isSuccess,
  })
  const people = useQuery({
    queryKey: ['members', 'assign'],
    queryFn: () => apiFetchPage<Member[]>('/members?page=0&size=100'),
    enabled: canWrite,
  })
  const sites = useQuery({
    queryKey: ['project-sites', projectId],
    queryFn: () => apiFetchPage<SiteRecord[]>(`/projects/${projectId}/sites?size=50`),
    enabled: canReadSites && project.isSuccess,
  })
  const saveProject = useMutation({
    mutationFn: () => apiFetch(`/projects/${projectId}`, {
      method: 'PATCH',
      body: JSON.stringify({
        projectNumber: record?.projectNumber,
        name,
        description: record?.description,
        clientId: record?.clientId,
        status: record?.status,
        managerMembershipId: record?.managerMembershipId,
        plannedStartDate: record?.plannedStartDate,
        plannedCompletionDate: record?.plannedCompletionDate,
        version: record?.version,
      }),
    }),
    onSuccess: () => {
      toast.push('Project updated')
      queryClient.invalidateQueries({ queryKey: ['project', projectId] })
    },
    onError: (reason: Error) => setError(reason.message),
  })
  const assign = useMutation({
    mutationFn: () => apiFetch(`/projects/${projectId}/members`, {
      method: 'POST',
      body: JSON.stringify({ membershipId, assignment, primary: assignment === 'MANAGER' }),
    }),
    onSuccess: () => {
      toast.push('Assignment saved')
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['project-members', projectId] })
      queryClient.invalidateQueries({ queryKey: ['project', projectId] })
    },
    onError: (reason: Error) => setError(reason.message),
  })
  const revise = useMutation({
    mutationFn: (contractId: string) => apiFetch(`/contracts/${contractId}/revisions`, { method: 'POST' }),
    onSuccess: () => {
      toast.push('Revision created')
      queryClient.invalidateQueries({ queryKey: ['contracts', projectId] })
    },
    onError: (reason: Error) => setError(reason.message),
  })
  const saveSite = useMutation({
    mutationFn: () => apiFetch(`/projects/${projectId}/sites`, {
      method: 'POST',
      body: JSON.stringify(sitePayload(siteForm)),
    }),
    onSuccess: () => {
      toast.push('Site saved')
      setSiteForm(emptySiteForm())
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['project-sites', projectId] })
      queryClient.invalidateQueries({ queryKey: ['sites'] })
    },
    onError: (reason: Error) => setError(reason.message),
  })
  const saveContract = useMutation({
    mutationFn: () => apiFetch('/contracts', {
      method: 'POST',
      body: JSON.stringify({
        ...contract,
        projectId,
        awardDate: contract.awardDate || null,
        commencementDate: contract.commencementDate || null,
        completionDate: contract.completionDate || null,
      }),
    }),
    onSuccess: () => {
      toast.push('Contract saved')
      setContract({ ...contract, contractNumber: '', originalValue: '' })
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['contracts', projectId] })
    },
    onError: (reason: Error) => setError(reason.message),
  })

  if (project.isLoading) return <Notice>Loading project…</Notice>
  if (project.isError) {
    return <ErrorText>{project.error instanceof ApiClientError ? project.error.message : 'Unable to load this project'}</ErrorText>
  }
  const record = project.data
  if (!record) return <Notice>Project not found.</Notice>

  return (
    <div className="space-y-6">
      <div>
        <Link className="text-sm text-brand-blue" to="/app/projects">Back to projects</Link>
        <p className="mt-2 text-xs font-medium uppercase tracking-wide text-slate-500">{record.projectNumber}</p>
        <h1 className="text-2xl font-semibold text-brand-text">{record.name}</h1>
        {canWrite && (
          <div className="mt-4 flex flex-col gap-2 sm:flex-row">
            <Input value={name || record.name} onChange={(event) => setName(event.target.value)} aria-label="Project name" />
            <Button onClick={() => saveProject.mutate()} disabled={saveProject.isPending}>{saveProject.isPending ? 'Saving…' : 'Update name'}</Button>
          </div>
        )}
        <p className="mt-1 text-sm text-slate-600">{record.clientName} · {record.status.replace('_', ' ')} · Manager {record.managerName}</p>
        {record.description && <p className="mt-3 text-sm text-slate-700">{record.description}</p>}
        <p className="mt-2 text-sm text-slate-600">{record.plannedStartDate || 'No start'} to {record.plannedCompletionDate || 'no completion'}</p>
      </div>
      <Card className="space-y-3">
        <h2 className="font-medium">People on this project</h2>
        {members.isLoading && <Notice>Loading assignments…</Notice>}
        {members.data?.length === 0 && <Notice>No one is assigned yet.</Notice>}
        <ul className="space-y-2">
          {members.data?.map((member) => (
            <li key={member.id} className="flex flex-col text-sm sm:flex-row sm:justify-between">
              <span>{member.fullName} · {member.email}</span>
              <span className="text-slate-500">{member.assignment}{member.primary ? ' · Primary' : ''}</span>
            </li>
          ))}
        </ul>
        {canWrite && (
          <div className="grid gap-3 md:grid-cols-[1fr_180px_auto]">
            <select className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={membershipId} onChange={(event) => setMembershipId(event.target.value)} aria-label="Member">
              <option value="">Choose a person</option>
              {people.data?.data.map((person) => <option key={person.membershipId} value={person.membershipId}>{person.fullName}</option>)}
            </select>
            <select className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={assignment} onChange={(event) => setAssignment(event.target.value)} aria-label="Assignment">
              {['MANAGER', 'SUPERVISOR', 'MEMBER', 'VIEWER'].map((item) => <option key={item} value={item}>{item}</option>)}
            </select>
            <Button onClick={() => assign.mutate()} disabled={!membershipId || assign.isPending}>Assign</Button>
          </div>
        )}
      </Card>
      {canReadSites && (
        <Card className="space-y-4">
          <h2 className="font-medium">Sites</h2>
          <p className="text-sm text-slate-600">Work locations on this project. Assignment history is kept on each site.</p>
          {sites.isLoading && <Notice>Loading sites…</Notice>}
          {sites.data?.data.length === 0 && <Notice>No sites on this project yet.</Notice>}
          <div className="space-y-2">
            {sites.data?.data.map((item) => (
              <Link key={item.id} to={`/app/sites/${item.id}`} className="block rounded-lg border border-slate-200 p-3 text-sm hover:bg-slate-50">
                <p className="font-medium">{item.siteCode} · {item.name}</p>
                <p className="text-slate-600">{item.status.replace('_', ' ')}{formatSiteDates(item) ? ` · ${formatSiteDates(item)}` : ''}{supervisorNames(item) ? ` · ${supervisorNames(item)}` : ''}</p>
              </Link>
            ))}
          </div>
          {canCreateSites && (
            <SiteForm
              value={siteForm}
              onChange={setSiteForm}
              onSubmit={() => {
                const parsed = siteSchema.safeParse(siteForm)
                if (!parsed.success) {
                  setError(parsed.error.issues[0]?.message ?? 'Check the site')
                  return
                }
                saveSite.mutate()
              }}
              pending={saveSite.isPending}
              submitLabel="Add site"
            />
          )}
        </Card>
      )}
      {canReadContracts && (
        <Card className="space-y-4">
          <h2 className="font-medium">Contracts</h2>
          <p className="text-sm text-slate-600">Commercial terms stay on the contract. A new revision keeps the previous amounts.</p>
          {contracts.isLoading && <Notice>Loading contracts…</Notice>}
          {contracts.data?.data.length === 0 && <Notice>No contracts yet.</Notice>}
          <div className="space-y-2">
            {contracts.data?.data.map((item) => (
              <div key={item.id} className="rounded-lg border border-slate-200 p-3 text-sm">
                <p className="font-medium"><Link className="hover:underline" to={`/app/contracts/${item.id}`}>{item.contractNumber} · Rev {item.revisionNumber}</Link></p>
                <p className="text-slate-600">{item.contractType} · {item.currency} {item.originalValue} · revised {item.revisedValue} · {item.status}</p>
                <ContractDateLine awardDate={item.awardDate} commencementDate={item.commencementDate} completionDate={item.completionDate} />
                {canWriteContracts && <Button className="mt-2" variant="secondary" onClick={() => revise.mutate(item.id)} disabled={revise.isPending}>New revision</Button>}
              </div>
            ))}
          </div>
          {canWriteContracts && (
            <div className="grid gap-4 md:grid-cols-2">
              <Field label="Contract number"><Input value={contract.contractNumber} onChange={(event) => setContract({ ...contract, contractNumber: event.target.value })} /></Field>
              <Field label="Type"><Input value={contract.contractType} onChange={(event) => setContract({ ...contract, contractType: event.target.value })} /></Field>
              <Field label="Currency"><Input value={contract.currency} onChange={(event) => setContract({ ...contract, currency: event.target.value })} /></Field>
              <Field label="Value"><Input value={contract.originalValue} onChange={(event) => setContract({ ...contract, originalValue: event.target.value })} placeholder="100000.00" /></Field>
              <Field label="Award date"><Input type="date" value={contract.awardDate} onChange={(event) => setContract({ ...contract, awardDate: event.target.value })} /></Field>
              <Field label="Commencement"><Input type="date" value={contract.commencementDate} onChange={(event) => setContract({ ...contract, commencementDate: event.target.value })} /></Field>
              <Field label="Completion"><Input type="date" value={contract.completionDate} onChange={(event) => setContract({ ...contract, completionDate: event.target.value })} /></Field>
              <Field label="Status">
                <select className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm" value={contract.status} onChange={(event) => setContract({ ...contract, status: event.target.value })}>
                  {['DRAFT', 'ACTIVE', 'CLOSED', 'CANCELLED'].map((item) => <option key={item} value={item}>{item}</option>)}
                </select>
              </Field>
              <div className="md:col-span-2">
                <Button onClick={() => {
                  const parsed = contractSchema.safeParse(contract)
                  if (!parsed.success) {
                    setError(parsed.error.issues[0]?.message ?? 'Check the contract')
                    return
                  }
                  saveContract.mutate()
                }} disabled={saveContract.isPending}>{saveContract.isPending ? 'Saving…' : 'Add contract'}</Button>
              </div>
            </div>
          )}
        </Card>
      )}
      {canReadDocuments && (
        <Card>
          <DocumentPanel entityType="PROJECT" entityId={record.id} />
        </Card>
      )}
      {error && <ErrorText>{error}</ErrorText>}
    </div>
  )
}
