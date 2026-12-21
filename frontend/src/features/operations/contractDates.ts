export function formatShortDate(value: string | null | undefined): string | null {
  if (!value?.trim()) return null
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value.trim())
  if (!match) return null
  const year = Number(match[1])
  const month = Number(match[2])
  const day = Number(match[3])
  const date = new Date(year, month - 1, day)
  if (
    Number.isNaN(date.getTime())
    || date.getFullYear() !== year
    || date.getMonth() !== month - 1
    || date.getDate() !== day
  ) {
    return null
  }
  return date.toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
}

export function formatContractDateLine(contract: {
  awardDate?: string | null
  commencementDate?: string | null
  completionDate?: string | null
}): string | null {
  const parts: string[] = []
  const award = formatShortDate(contract.awardDate)
  const starts = formatShortDate(contract.commencementDate)
  const ends = formatShortDate(contract.completionDate)
  if (award) parts.push(`Award ${award}`)
  if (starts) parts.push(`Starts ${starts}`)
  if (ends) parts.push(`Ends ${ends}`)
  return parts.length > 0 ? parts.join(' · ') : null
}
