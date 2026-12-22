import { describe, expect, it } from 'vitest'
import { employmentTypeLabel, linkedLoginLabel, workerStatusLabel } from './workerDisplay'

describe('worker display', () => {
  it('labels type, status, and linked logins without exposing membership ids', () => {
    expect(employmentTypeLabel('CONTRACTOR')).toBe('Contractor')
    expect(workerStatusLabel('INACTIVE')).toBe('Inactive')
    expect(linkedLoginLabel({ membershipId: null, membershipName: null, membershipEmail: null })).toBe('No linked login')
    expect(linkedLoginLabel({
      membershipId: 'secret-id',
      membershipName: 'Asha Rao',
      membershipEmail: 'asha@example.com',
    })).toBe('Asha Rao · asha@example.com')
    expect(linkedLoginLabel({
      membershipId: 'secret-id',
      membershipName: 'Asha Rao',
      membershipEmail: 'asha@example.com',
    })).not.toContain('secret-id')
  })
})
