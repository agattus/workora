import { describe, expect, it } from 'vitest'
import { moneyLabel, requirementCategoryLabel, tenderStatusLabel, tenderTypeLabel } from './tenderDisplay'

describe('tender display', () => {
  it('labels lifecycle states and money without inventing values', () => {
    expect(tenderStatusLabel('READY_TO_SUBMIT')).toBe('Ready to submit')
    expect(tenderTypeLabel('EOI')).toBe('Expression of interest')
    expect(requirementCategoryLabel('SIMILAR_WORK')).toBe('Similar work experience')
    expect(moneyLabel('INR', '250000.50')).toBe('INR 250000.50')
    expect(moneyLabel('INR', null)).toBeNull()
  })
})
