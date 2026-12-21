import { formatShortDate } from '../operations/contractDates'
import type { SiteRecord } from '../../lib/types'

export function formatSiteDates(site: Pick<SiteRecord, 'startDate' | 'expectedCompletionDate'>): string | null {
  const start = formatShortDate(site.startDate)
  const end = formatShortDate(site.expectedCompletionDate)
  if (!start && !end) return null
  if (start && end) return `${start} – ${end}`
  if (start) return `Starts ${start}`
  return `Due ${end}`
}

export function supervisorNames(site: Pick<SiteRecord, 'currentAssignments'>): string | null {
  const names = site.currentAssignments
    .filter((item) => item.assignment === 'SUPERVISOR')
    .map((item) => item.fullName)
  return names.length ? names.join(', ') : null
}
