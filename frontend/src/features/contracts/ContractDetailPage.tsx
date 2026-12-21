import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router-dom'
import { Card } from '../../components/ui/card'
import { ApiClientError, apiFetch } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { ContractRecord } from '../../lib/types'
import { DocumentPanel } from '../documents/DocumentPanel'
import { ContractDateLine } from '../operations/ContractDateLine'
import { ErrorText, Notice } from '../operations/fields'

export function ContractDetailPage() {
  const { contractId = '' } = useParams()
  const { hasPermission } = useAuth()
  const canReadDocuments = hasPermission('documents:read')
  const contract = useQuery({
    queryKey: ['contract', contractId],
    queryFn: () => apiFetch<ContractRecord>(`/contracts/${contractId}`),
    enabled: Boolean(contractId),
  })

  if (contract.isLoading) return <Notice>Loading contract…</Notice>
  if (contract.isError) {
    return <ErrorText>{contract.error instanceof ApiClientError ? contract.error.message : 'Unable to load this contract'}</ErrorText>
  }
  const record = contract.data
  if (!record) return <Notice>Contract not found.</Notice>

  return (
    <div className="space-y-6">
      <div>
        <Link className="text-sm text-brand-blue" to="/app/contracts">Back to contracts</Link>
        <p className="mt-2 text-xs font-medium uppercase tracking-wide text-slate-500">{record.contractNumber} · Rev {record.revisionNumber}</p>
        <h1 className="text-2xl font-semibold text-brand-text">{record.projectName}</h1>
        <p className="mt-1 text-sm text-slate-600">
          <Link className="text-brand-blue hover:underline" to={`/app/projects/${record.projectId}`}>{record.projectNumber}</Link>
          {' · '}{record.contractType} · {record.currency} {record.originalValue} original · {record.revisedValue} revised · {record.status}
        </p>
        <ContractDateLine awardDate={record.awardDate} commencementDate={record.commencementDate} completionDate={record.completionDate} />
      </div>
      {canReadDocuments && (
        <Card>
          <DocumentPanel entityType="CONTRACT" entityId={record.id} />
        </Card>
      )}
    </div>
  )
}
