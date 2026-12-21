import { describe, expect, it } from 'vitest'
import { isoDateInTimeZone } from './reportDate'

describe('isoDateInTimeZone', () => {
  it('formats the company-local calendar date, not UTC', () => {
    const instant = new Date('2026-12-21T22:30:00Z')
    expect(isoDateInTimeZone('Pacific/Kiritimati', instant)).toBe('2026-12-22')
    expect(isoDateInTimeZone('UTC', instant)).toBe('2026-12-21')
  })
})
