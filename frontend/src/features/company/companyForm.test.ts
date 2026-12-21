import { describe, expect, it } from 'vitest'
import { companyFormSchema } from './companyForm'

const valid = {
  legalName: 'Northline Works Private Limited',
  displayName: 'Northline Works',
  financialYearStartMonth: 4,
  currency: 'INR',
  dateFormat: 'DD/MM/YYYY',
  language: 'en',
  timezone: 'Asia/Kolkata',
}

describe('companyFormSchema', () => {
  it('accepts a blank optional email and rejects invalid values', () => {
    expect(companyFormSchema.safeParse({ ...valid, email: '' }).success).toBe(true)
    expect(companyFormSchema.safeParse({ ...valid, email: 'not-an-email' }).success).toBe(false)
    expect(companyFormSchema.safeParse({ ...valid, website: 'not-a-url' }).success).toBe(false)
    expect(companyFormSchema.safeParse({ ...valid, currency: 'ZZ' }).success).toBe(false)
    expect(companyFormSchema.safeParse({ ...valid, legalName: '' }).success).toBe(false)
  })
})
