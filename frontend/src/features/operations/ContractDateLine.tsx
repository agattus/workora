import { formatContractDateLine } from './contractDates'

export function ContractDateLine(contract: {
  awardDate?: string | null
  commencementDate?: string | null
  completionDate?: string | null
}) {
  const line = formatContractDateLine(contract)
  if (!line) return null
  return <p className="text-sm text-slate-600">{line}</p>
}
