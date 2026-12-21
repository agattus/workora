import { describe, expect, it } from 'vitest'
import { formatSiteDates, supervisorNames } from './siteDisplay'

describe('site display', () => {
  it('formats dates and supervisor names', () => {
    expect(formatSiteDates({ startDate: '2026-01-15', expectedCompletionDate: '2026-12-31' })).toBe('15 Jan 2026 – 31 Dec 2026')
    expect(formatSiteDates({ startDate: '2026-01-15', expectedCompletionDate: null })).toBe('Starts 15 Jan 2026')
    expect(formatSiteDates({ startDate: null, expectedCompletionDate: null })).toBeNull()
    expect(supervisorNames({
      currentAssignments: [
        { assignmentId: '1', membershipId: 'm1', fullName: 'Sue', assignment: 'SUPERVISOR' },
        { assignmentId: '2', membershipId: 'm2', fullName: 'Eli', assignment: 'MEMBER' },
      ],
    })).toBe('Sue')
  })
})
