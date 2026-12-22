import { z } from 'zod'

const money = z.string().regex(/^\d{1,16}(\.\d{1,2})?$/, 'Enter an amount with up to 2 decimal places')
const dateOrder = (start?: string, end?: string) => !start || !end || end >= start

export const clientSchema = z.object({
  displayName: z.string().trim().min(1, 'Client name is required').max(200),
  contactName: z.string().max(200).optional(),
  email: z.string().max(320).optional(),
  phone: z.string().max(50).optional(),
  billingLine1: z.string().max(200).optional(),
  billingCity: z.string().max(100).optional(),
  billingCountry: z.string().max(100).optional(),
  status: z.enum(['ACTIVE', 'INACTIVE']),
})

export const projectSchema = z
  .object({
    projectNumber: z.string().trim().min(1, 'Project number is required').max(64),
    name: z.string().trim().min(1, 'Project name is required').max(200),
    description: z.string().max(4000).optional(),
    clientId: z.string().uuid('Choose a client'),
    status: z.enum(['DRAFT', 'ACTIVE', 'ON_HOLD', 'COMPLETED', 'CLOSED', 'CANCELLED']),
    plannedStartDate: z.string().optional(),
    plannedCompletionDate: z.string().optional(),
  })
  .refine((value) => dateOrder(value.plannedStartDate, value.plannedCompletionDate), {
    message: 'Completion date cannot be before the start date',
    path: ['plannedCompletionDate'],
  })

export const contractSchema = z
  .object({
    contractNumber: z.string().trim().min(1, 'Contract number is required').max(64),
    contractType: z.string().trim().min(1, 'Contract type is required').max(80),
    currency: z.string().regex(/^[A-Za-z]{3}$/, 'Use a 3-letter currency code'),
    originalValue: money,
    awardDate: z.string().optional(),
    commencementDate: z.string().optional(),
    completionDate: z.string().optional(),
    status: z.enum(['DRAFT', 'ACTIVE', 'CLOSED', 'CANCELLED']),
  })
  .refine((value) => dateOrder(value.commencementDate, value.completionDate), {
    message: 'Completion date cannot be before the commencement date',
    path: ['completionDate'],
  })

export const siteSchema = z
  .object({
    name: z.string().trim().min(1, 'Site name is required').max(200),
    siteCode: z.string().trim().regex(/^[A-Za-z0-9._-]{2,64}$/, 'Use 2–64 letters, numbers, dots, underscores, or hyphens'),
    description: z.string().max(4000).optional(),
    addressLine1: z.string().max(200).optional(),
    city: z.string().max(100).optional(),
    country: z.string().max(100).optional(),
    locationLabel: z.string().max(200).optional(),
    latitude: z.string().optional(),
    longitude: z.string().optional(),
    status: z.enum(['PLANNED', 'ACTIVE', 'ON_HOLD', 'COMPLETED', 'CANCELLED']),
    startDate: z.string().optional(),
    expectedCompletionDate: z.string().optional(),
  })
  .refine((value) => dateOrder(value.startDate, value.expectedCompletionDate), {
    message: 'Expected completion cannot be before the start date',
    path: ['expectedCompletionDate'],
  })
  .refine((value) => Boolean(value.latitude?.trim()) === Boolean(value.longitude?.trim()), {
    message: 'Latitude and longitude must both be set or both empty',
    path: ['longitude'],
  })

const optionalCount = z.string().optional().refine((value) => {
  if (!value?.trim()) return true
  return /^\d{1,5}$/.test(value.trim())
}, 'Enter a whole number of 0 or more')

export const workerSchema = z.object({
  workerCode: z.string().trim().min(1, 'Worker code is required').max(64),
  fullName: z.string().trim().min(1, 'Worker name is required').max(200),
  phone: z.string().max(50).optional().refine(
    (value) => !value?.trim() || /^[+0-9().\s-]{6,50}$/.test(value.trim()),
    'Enter a valid phone number',
  ),
  email: z.string().max(320).optional().refine(
    (value) => !value?.trim() || /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value.trim()),
    'Enter a valid email address',
  ),
  designation: z.string().max(120).optional(),
  employmentType: z.enum(['EMPLOYEE', 'CONTRACTOR', 'TEMPORARY']),
  status: z.enum(['ACTIVE', 'INACTIVE']),
  joiningDate: z.string().optional().refine(
    (value) => !value?.trim() || /^\d{4}-\d{2}-\d{2}$/.test(value),
    'Joining date is invalid',
  ),
  membershipId: z.string().optional(),
  notes: z.string().max(2000).optional(),
})

const optionalMoney = z.string().optional().refine((value) => {
  if (!value?.trim()) return true
  return /^\d{1,16}(\.\d{1,2})?$/.test(value.trim())
}, 'Enter an amount with up to 2 decimal places')

const optionalIsoDate = z.string().optional().refine(
  (value) => !value?.trim() || /^\d{4}-\d{2}-\d{2}$/.test(value),
  'Enter a valid date',
)

export const tenderSchema = z
  .object({
    tenderReference: z.string().max(80).optional(),
    title: z.string().trim().min(1, 'Tender title is required').max(300),
    description: z.string().max(8000).optional(),
    issuingOrganization: z.string().max(200).optional(),
    department: z.string().max(200).optional(),
    location: z.string().max(200).optional(),
    industry: z.string().max(80).optional(),
    tenderType: z.enum(['OPEN', 'LIMITED', 'SINGLE', 'EOI', 'RFP', 'RFQ', 'OTHER']),
    estimatedValue: optionalMoney,
    currency: z.string().optional().refine((value) => !value?.trim() || /^[A-Za-z]{3}$/.test(value.trim()), 'Use a 3-letter currency code'),
    emdAmount: optionalMoney,
    tenderFee: optionalMoney,
    publicationDate: optionalIsoDate,
    documentDownloadDeadline: optionalIsoDate,
    clarificationDeadline: optionalIsoDate,
    submissionDeadline: optionalIsoDate,
    openingDate: optionalIsoDate,
    expectedCompletionPeriod: z.string().max(120).optional(),
    internalNotes: z.string().max(4000).optional(),
    zone: z.string().max(80).optional(),
    packageNumber: z.string().max(80).optional(),
  })
  .refine((value) => dateOrder(value.publicationDate, value.submissionDeadline), {
    message: 'Submission deadline cannot be before publication date',
    path: ['submissionDeadline'],
  })
  .refine((value) => dateOrder(value.publicationDate, value.documentDownloadDeadline), {
    message: 'Document download deadline cannot be before publication date',
    path: ['documentDownloadDeadline'],
  })
  .refine((value) => dateOrder(value.publicationDate, value.clarificationDeadline), {
    message: 'Clarification deadline cannot be before publication date',
    path: ['clarificationDeadline'],
  })
  .refine((value) => dateOrder(value.clarificationDeadline, value.submissionDeadline), {
    message: 'Submission deadline cannot be before the clarification deadline',
    path: ['submissionDeadline'],
  })
  .refine((value) => dateOrder(value.documentDownloadDeadline, value.submissionDeadline), {
    message: 'Submission deadline cannot be before the document download deadline',
    path: ['submissionDeadline'],
  })
  .refine((value) => dateOrder(value.publicationDate, value.openingDate), {
    message: 'Opening date cannot be before publication date',
    path: ['openingDate'],
  })
  .refine((value) => dateOrder(value.submissionDeadline, value.openingDate), {
    message: 'Opening date cannot be before the submission deadline',
    path: ['openingDate'],
  })

export const tenderRequirementSchema = z.object({
  title: z.string().trim().min(1, 'Requirement title is required').max(300),
  description: z.string().max(4000).optional(),
  category: z.enum(['TECHNICAL', 'SIMILAR_WORK', 'FINANCIAL_TURNOVER', 'EMD', 'CERTIFICATES', 'STATUTORY', 'DECLARATIONS', 'OTHER']),
  mandatory: z.boolean(),
  status: z.enum(['NOT_STARTED', 'IN_PROGRESS', 'SATISFIED', 'NOT_APPLICABLE']),
  notes: z.string().max(2000).optional(),
  supportingDocumentId: z.string().optional(),
})

export const dailyReportSchema = z.object({
  reportDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/, 'Report date is required'),
  weather: z.string().max(80).optional(),
  workDone: z.string().max(8000).optional(),
  plannedNextDay: z.string().max(4000).optional(),
  issues: z.string().max(4000).optional(),
  safetyNotes: z.string().max(4000).optional(),
  labourCount: optionalCount,
  staffCount: optionalCount,
  visitorCount: optionalCount,
})
