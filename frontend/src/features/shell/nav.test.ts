import { describe, expect, it } from 'vitest'
import { primaryNav } from './nav'

describe('navigation', () => {
  it('includes honest destinations for later-phase modules', () => {
    expect(primaryNav.map((item) => item.label)).toEqual([
      'Overview',
      'Projects',
      'Workforce',
      'Site Operations',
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
})
