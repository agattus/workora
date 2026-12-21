import { describe, expect, it } from 'vitest'
import { clientSchema, contractSchema, projectSchema, siteSchema } from './schemas'

describe('operations forms', () => {
  it('requires a client name and a decimal contract value', () => {
    expect(clientSchema.safeParse({ displayName: '  ', status: 'ACTIVE' }).success).toBe(false)
    expect(contractSchema.safeParse({
      contractNumber: 'C-1',
      contractType: 'Item rate',
      currency: 'INR',
      originalValue: '10.255',
      status: 'DRAFT',
    }).success).toBe(false)
    expect(projectSchema.safeParse({
      projectNumber: 'P-1',
      name: 'Depot',
      clientId: '11111111-1111-1111-1111-111111111111',
      status: 'ACTIVE',
      plannedStartDate: '2026-02-01',
      plannedCompletionDate: '2026-01-01',
    }).success).toBe(false)
  })

  it('requires a site code and paired coordinates', () => {
    expect(siteSchema.safeParse({
      name: 'Yard',
      siteCode: 'Y',
      status: 'ACTIVE',
    }).success).toBe(false)
    expect(siteSchema.safeParse({
      name: 'Yard',
      siteCode: 'YA-1',
      status: 'ACTIVE',
      startDate: '2026-02-01',
      expectedCompletionDate: '2026-01-01',
    }).success).toBe(false)
    expect(siteSchema.safeParse({
      name: 'Yard',
      siteCode: 'YA-1',
      status: 'ACTIVE',
      latitude: '18.5',
    }).success).toBe(false)
    expect(siteSchema.safeParse({
      name: 'Yard',
      siteCode: 'YA-1',
      status: 'PLANNED',
    }).success).toBe(true)
  })
})
