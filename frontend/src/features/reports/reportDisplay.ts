import type { DailySiteReportStatus } from '../../lib/types'

export function reportStatusLabel(status: DailySiteReportStatus): string {
  switch (status) {
    case 'DRAFT':
      return 'Draft'
    case 'SUBMITTED':
      return 'Submitted'
    case 'REVIEWED':
      return 'Reviewed'
    case 'RETURNED':
      return 'Returned'
  }
}

export function countValue(value: string): number | null {
  const trimmed = value.trim()
  if (!trimmed) return null
  return Number(trimmed)
}
