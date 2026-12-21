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
