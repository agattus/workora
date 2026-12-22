import type { TenderRequirementCategory, TenderRequirementStatus, TenderStatus, TenderType } from '../../lib/types'

export const tenderStatuses: TenderStatus[] = [
  'DRAFT',
  'UNDER_REVIEW',
  'READY_TO_SUBMIT',
  'SUBMITTED',
  'AWARDED',
  'NOT_AWARDED',
  'CANCELLED',
]

export const tenderTypes: TenderType[] = ['OPEN', 'LIMITED', 'SINGLE', 'EOI', 'RFP', 'RFQ', 'OTHER']

export const requirementCategories: TenderRequirementCategory[] = [
  'TECHNICAL',
  'SIMILAR_WORK',
  'FINANCIAL_TURNOVER',
  'EMD',
  'CERTIFICATES',
  'STATUTORY',
  'DECLARATIONS',
  'OTHER',
]

export const requirementStatuses: TenderRequirementStatus[] = [
  'NOT_STARTED',
  'IN_PROGRESS',
  'SATISFIED',
  'NOT_APPLICABLE',
]

export function tenderStatusLabel(status: string): string {
  if (status === 'DRAFT') return 'Draft'
  if (status === 'UNDER_REVIEW') return 'Under review'
  if (status === 'READY_TO_SUBMIT') return 'Ready to submit'
  if (status === 'SUBMITTED') return 'Submitted'
  if (status === 'AWARDED') return 'Awarded'
  if (status === 'NOT_AWARDED') return 'Not awarded'
  if (status === 'CANCELLED') return 'Cancelled'
  return status
}

export function tenderTypeLabel(type: string): string {
  if (type === 'OPEN') return 'Open'
  if (type === 'LIMITED') return 'Limited'
  if (type === 'SINGLE') return 'Single'
  if (type === 'EOI') return 'Expression of interest'
  if (type === 'RFP') return 'RFP'
  if (type === 'RFQ') return 'RFQ'
  if (type === 'OTHER') return 'Other'
  return type
}

export function requirementCategoryLabel(category: string): string {
  if (category === 'TECHNICAL') return 'Technical eligibility'
  if (category === 'SIMILAR_WORK') return 'Similar work experience'
  if (category === 'FINANCIAL_TURNOVER') return 'Financial turnover'
  if (category === 'EMD') return 'EMD / bid security'
  if (category === 'CERTIFICATES') return 'Required certificates'
  if (category === 'STATUTORY') return 'Statutory compliance'
  if (category === 'DECLARATIONS') return 'Declarations'
  return 'Other'
}

export function requirementStatusLabel(status: string): string {
  if (status === 'NOT_STARTED') return 'Not started'
  if (status === 'IN_PROGRESS') return 'In progress'
  if (status === 'SATISFIED') return 'Satisfied'
  if (status === 'NOT_APPLICABLE') return 'Not applicable'
  return status
}

export function moneyLabel(currency: string, amount: string | null | undefined): string | null {
  if (!amount) return null
  return `${currency} ${amount}`
}
