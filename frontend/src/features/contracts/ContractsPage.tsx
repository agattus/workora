import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Card } from '../../components/ui/card'
import { ApiClientError, apiFetchPage } from '../../lib/api'
import type { ContractRecord } from '../../lib/types'
import { ContractDateLine } from '../operations/ContractDateLine'
import { ErrorText, Notice } from '../operations/fields'

export function ContractsPage() {
  const [status, setStatus] = useState('')
  const contracts = useQuery({
    queryKey: ['contracts', 'all', status],
    queryFn: () => apiFetchPage<ContractRecord[]>(`/contracts?page=0&size=50${status ? `&status=${status}` : ''}`),
  })

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-brand-text">Contracts</h1>
        <p className="mt-1 text-sm text-slate-600">Revisions keep the earlier commercial values. You only see contracts for projects you can access.</p>
      </div>
      <select className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm md:w-56" value={status} onChange={(event) => setStatus(event.target.value)} aria-label="Filter contract status">
        <option value="">All statuses</option>
        {['DRAFT', 'ACTIVE', 'SUPERSEDED', 'CLOSED', 'CANCELLED'].map((item) => <option key={item} value={item}>{item}</option>)}
      </select>
      {contracts.isLoading && <Notice>Loading contracts…</Notice>}
      {contracts.isError && <ErrorText>{contracts.error instanceof ApiClientError ? contracts.error.message : 'Unable to load contracts'}</ErrorText>}
      {contracts.data && contracts.data.data.length === 0 && <Notice>No contracts yet.</Notice>}
      <div className="grid gap-3">
        {contracts.data?.data.map((contract) => (
          <Card key={contract.id}>
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
              <Link className="hover:underline" to={`/app/contracts/${contract.id}`}>{contract.contractNumber} · Rev {contract.revisionNumber}</Link>
            </p>
            <h2 className="font-medium"><Link className="hover:underline" to={`/app/projects/${contract.projectId}`}>{contract.projectName}</Link></h2>
            <p className="text-sm text-slate-600">{contract.projectNumber} · {contract.contractType}</p>
            <p className="text-sm text-slate-600">{contract.currency} {contract.originalValue} original · {contract.revisedValue} revised · {contract.status}</p>
            <ContractDateLine awardDate={contract.awardDate} commencementDate={contract.commencementDate} completionDate={contract.completionDate} />
          </Card>
        ))}
      </div>
    </div>
  )
}
