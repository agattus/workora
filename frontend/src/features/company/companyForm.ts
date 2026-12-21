import { z } from 'zod'

export const DATE_FORMATS = ['DD/MM/YYYY', 'MM/DD/YYYY', 'YYYY-MM-DD'] as const
export const LANGUAGES = [
  { value: 'en', label: 'English' },
  { value: 'hi', label: 'Hindi' },
] as const
export const CURRENCIES = ['INR', 'USD', 'EUR', 'GBP', 'AED', 'SGD', 'AUD', 'CAD', 'JPY', 'CHF'] as const
export const TIMEZONES = [
  'Asia/Kolkata',
  'Asia/Dubai',
  'Asia/Singapore',
  'Europe/London',
  'Europe/Berlin',
  'America/New_York',
  'America/Los_Angeles',
  'Australia/Sydney',
  'UTC',
] as const

const optionalText = (max: number, label: string) =>
  z.string().max(max, `${label} must be ${max} characters or fewer`).optional()

export const companyFormSchema = z.object({
  legalName: z.string().min(2, 'Legal name must be at least 2 characters').max(200, 'Legal name must be 200 characters or fewer'),
  displayName: z.string().min(2, 'Display name must be at least 2 characters').max(200, 'Display name must be 200 characters or fewer'),
  addressLine1: optionalText(200, 'Address line 1'),
  addressLine2: optionalText(200, 'Address line 2'),
  city: optionalText(100, 'City'),
  state: optionalText(100, 'State'),
  postalCode: optionalText(32, 'Postal code'),
  country: optionalText(100, 'Country'),
  phone: z.string().max(50, 'Phone must be 50 characters or fewer').optional().refine(
    (value) => !value || (/^[+0-9()\-\s]{7,50}$/.test(value) && value.replace(/\D/g, '').length >= 7 && value.replace(/\D/g, '').length <= 15),
    'Enter a valid phone number',
  ),
  email: z.string().max(320, 'Email must be 320 characters or fewer').email('Enter a valid email').or(z.literal('')).optional(),
  website: z.string().max(200, 'Website must be 200 characters or fewer').optional().refine(
    (value) => !value || /^https?:\/\/[^\s/$.?#].[^\s]*$/i.test(value),
    'Enter a valid website URL',
  ),
  taxRegistrationNumber: optionalText(100, 'Tax registration'),
  businessType: optionalText(100, 'Business type'),
  financialYearStartMonth: z.coerce.number().min(1, 'Choose a month from 1 to 12').max(12, 'Choose a month from 1 to 12'),
  currency: z.string().refine((value) => CURRENCIES.includes(value as typeof CURRENCIES[number]) || /^[A-Z]{3}$/.test(value), 'Use a supported ISO 4217 currency code'),
  dateFormat: z.enum(DATE_FORMATS, { message: 'Use a supported date format' }),
  language: z.enum(['en', 'hi'], { message: 'Use a supported language' }),
  timezone: z.string().min(1, 'Timezone is required').max(64, 'Timezone must be 64 characters or fewer'),
})

export type CompanyFormValues = z.infer<typeof companyFormSchema>
