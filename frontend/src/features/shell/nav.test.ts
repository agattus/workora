import { describe, expect, it } from 'vitest'
import { primaryNav } from './nav'

describe('navigation', () => {
  it('includes honest destinations for later-phase modules', () => {
    expect(primaryNav.map((item) => item.label)).toEqual([
      'Overview',
      'Clients',
      'Projects',
      'Contracts',
      'Tenders',
      'Workforce',
      'Sites',
      'Daily reports',
      'Attendance',
      'Inventory',
      'Procurement',
      'Finance',
      'Billing',
      'Documents',
      'Reports',
      'Workora AI',
      'Settings',
    ])
  })

  it('marks unimplemented modules as coming soon and keeps Phase 0 modules available', () => {
    const comingSoon = primaryNav.filter((item) => item.comingSoon).map((item) => item.label)
    expect(comingSoon).toEqual([
      'Inventory',
      'Procurement',
      'Finance',
      'Billing',
      'Reports',
      'Workora AI',
    ])
    expect(primaryNav.find((item) => item.label === 'Overview')?.comingSoon).toBeUndefined()
    expect(primaryNav.find((item) => item.label === 'Settings')?.permission).toBe('company:read')
    expect(primaryNav.find((item) => item.label === 'Projects')?.comingSoon).toBeUndefined()
    expect(primaryNav.find((item) => item.label === 'Contracts')?.permission).toBe('contracts:read')
    expect(primaryNav.find((item) => item.label === 'Tenders')?.permission).toBe('tenders:read')
    expect(primaryNav.find((item) => item.label === 'Tenders')?.comingSoon).toBeUndefined()
    expect(primaryNav.find((item) => item.label === 'Sites')?.permission).toBe('sites:read')
    expect(primaryNav.find((item) => item.label === 'Sites')?.comingSoon).toBeUndefined()
    expect(primaryNav.find((item) => item.label === 'Daily reports')?.permission).toBe('reports:read')
    expect(primaryNav.find((item) => item.label === 'Daily reports')?.comingSoon).toBeUndefined()
    expect(primaryNav.find((item) => item.label === 'Attendance')?.permission).toBe('attendance:read')
    expect(primaryNav.find((item) => item.label === 'Attendance')?.comingSoon).toBeUndefined()
    expect(primaryNav.find((item) => item.label === 'Workforce')?.permission).toBe('workforce:read')
    expect(primaryNav.find((item) => item.label === 'Workforce')?.comingSoon).toBeUndefined()
    expect(primaryNav.find((item) => item.label === 'Documents')?.permission).toBe('documents:read')
    expect(primaryNav.find((item) => item.label === 'Documents')?.comingSoon).toBeUndefined()
    expect(primaryNav.find((item) => item.label === 'Reports')?.comingSoon).toBe(true)
  })
})
