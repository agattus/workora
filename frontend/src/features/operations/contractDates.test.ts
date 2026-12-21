import { describe, expect, it } from 'vitest'
import { formatContractDateLine, formatShortDate } from './contractDates'

describe('formatShortDate', () => {
  it('formats a calendar date in a short locale form', () => {
    expect(formatShortDate('2026-01-15')).toBe('15 Jan 2026')
  })

  it('omits empty and invalid values', () => {
    expect(formatShortDate(null)).toBeNull()
    expect(formatShortDate('')).toBeNull()
    expect(formatShortDate('   ')).toBeNull()
    expect(formatShortDate('not-a-date')).toBeNull()
    expect(formatShortDate('2026-02-31')).toBeNull()
  })
})

describe('formatContractDateLine', () => {
  it('joins all three dates with the expected labels', () => {
    expect(formatContractDateLine({
      awardDate: '2026-01-15',
      commencementDate: '2026-02-01',
      completionDate: '2026-12-31',
    })).toBe('Award 15 Jan 2026 · Starts 1 Feb 2026 · Ends 31 Dec 2026')
  })

  it('omits empty date labels when only some dates are present', () => {
    expect(formatContractDateLine({
      awardDate: '2026-01-15',
      commencementDate: null,
      completionDate: '',
    })).toBe('Award 15 Jan 2026')
    expect(formatContractDateLine({
      awardDate: null,
      commencementDate: '2026-02-01',
      completionDate: '2026-12-31',
    })).toBe('Starts 1 Feb 2026 · Ends 31 Dec 2026')
  })

  it('returns nothing for a draft contract with no dates', () => {
    expect(formatContractDateLine({
      awardDate: null,
      commencementDate: null,
      completionDate: null,
    })).toBeNull()
  })
})
