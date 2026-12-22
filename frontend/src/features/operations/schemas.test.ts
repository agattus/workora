import { describe, expect, it } from 'vitest'
import { clientSchema, contractSchema, dailyReportSchema, projectSchema, siteSchema, tenderSchema, workerSchema } from './schemas'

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

  it('requires a worker code, name, and valid optional email', () => {
    expect(workerSchema.safeParse({
      workerCode: '  ',
      fullName: 'Ravi',
      employmentType: 'CONTRACTOR',
      status: 'ACTIVE',
    }).success).toBe(false)
    expect(workerSchema.safeParse({
      workerCode: 'W-1',
      fullName: '  ',
      employmentType: 'CONTRACTOR',
      status: 'ACTIVE',
    }).success).toBe(false)
    expect(workerSchema.safeParse({
      workerCode: 'W-1',
      fullName: 'Ravi',
      email: 'not-an-email',
      employmentType: 'CONTRACTOR',
      status: 'ACTIVE',
    }).success).toBe(false)
    expect(workerSchema.safeParse({
      workerCode: 'W-1',
      fullName: 'Ravi',
      phone: '9990001111',
      email: 'ravi@example.com',
      employmentType: 'CONTRACTOR',
      status: 'ACTIVE',
    }).success).toBe(true)
  })

  it('requires a report date and non-negative headcounts', () => {
    expect(dailyReportSchema.safeParse({ reportDate: '21-12-2026' }).success).toBe(false)
    expect(dailyReportSchema.safeParse({ reportDate: '2026-12-21', labourCount: '-1' }).success).toBe(false)
    expect(dailyReportSchema.safeParse({
      reportDate: '2026-12-21',
      labourCount: '12',
      staffCount: '2',
      visitorCount: '0',
    }).success).toBe(true)
  })

  it('requires a tender title and decimal-safe amounts', () => {
    expect(tenderSchema.safeParse({
      title: '  ',
      tenderType: 'OPEN',
    }).success).toBe(false)
    expect(tenderSchema.safeParse({
      title: 'Depot package',
      tenderType: 'OPEN',
      estimatedValue: '10.255',
    }).success).toBe(false)
    expect(tenderSchema.safeParse({
      title: 'Depot package',
      tenderType: 'OPEN',
      estimatedValue: '250000.50',
      publicationDate: '2026-02-01',
      submissionDeadline: '2026-01-01',
    }).success).toBe(false)
    expect(tenderSchema.safeParse({
      title: 'Depot package',
      tenderType: 'RFP',
      estimatedValue: '250000.50',
      publicationDate: '2026-01-01',
      submissionDeadline: '2026-02-01',
    }).success).toBe(true)
    expect(tenderSchema.safeParse({
      title: 'Depot package',
      tenderType: 'OPEN',
      publicationDate: '2026-02-01',
      clarificationDeadline: '2026-01-15',
      submissionDeadline: '2026-03-01',
    }).success).toBe(false)
    expect(tenderSchema.safeParse({
      title: 'Depot package',
      tenderType: 'OPEN',
      publicationDate: '2026-01-01',
      submissionDeadline: '2026-02-01',
      openingDate: '2026-01-20',
    }).success).toBe(false)
    expect(tenderSchema.safeParse({
      title: 'Depot package',
      tenderType: 'OPEN',
      publicationDate: '2026-01-01',
      documentDownloadDeadline: '2026-01-10',
      clarificationDeadline: '2026-01-15',
      submissionDeadline: '2026-02-01',
      openingDate: '2026-02-02',
    }).success).toBe(true)
  })
})
