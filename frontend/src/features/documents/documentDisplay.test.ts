import { describe, expect, it } from 'vitest'
import { entityHref, entityTypeLabel, fileTypeLabel, formatFileSize, isAllowedDocument, scanStatusLabel } from './documentDisplay'

describe('document display', () => {
  it('never labels an unscanned file as clean', () => {
    expect(scanStatusLabel('NOT_SCANNED')).toBe('Not scanned')
    expect(scanStatusLabel('CLEAN')).toBe('Clean')
  })

  it('labels implemented entity types and routes to existing detail pages', () => {
    expect(entityTypeLabel('SITE_REPORT')).toBe('Site report')
    expect(entityHref('PROJECT', 'p1')).toBe('/app/projects/p1')
    expect(entityHref('CONTRACT', 'c1')).toBe('/app/contracts/c1')
    expect(entityHref('SITE', 's1')).toBe('/app/sites/s1')
    expect(entityHref('SITE_REPORT', 'r1')).toBe('/app/daily-reports/r1')
    expect(entityTypeLabel('TENDER')).toBe('Tender')
    expect(entityHref('TENDER', 't1')).toBe('/app/tenders/t1')
    expect(fileTypeLabel('award.pdf', 'application/pdf')).toBe('PDF')
  })

  it('rejects unsupported types and oversized files before upload', () => {
    const allowed = ['pdf', 'png']
    expect(isAllowedDocument(new File(['%PDF'], 'spec.pdf', { type: 'application/pdf' }), allowed, 1000)).toBeNull()
    expect(isAllowedDocument(new File(['x'], 'payload.exe'), allowed, 1000)).toBe('This file type is not supported')
    expect(isAllowedDocument(new File(['0123456789'], 'spec.pdf'), allowed, 4)).toBe('This file is larger than the allowed upload size')
  })

  it('formats byte sizes for the list', () => {
    expect(formatFileSize(512)).toBe('512 B')
    expect(formatFileSize(2048)).toBe('2 KB')
  })
})
