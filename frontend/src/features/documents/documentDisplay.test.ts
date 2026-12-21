import { describe, expect, it } from 'vitest'
import { formatFileSize, isAllowedDocument, scanStatusLabel } from './documentDisplay'

describe('document display', () => {
  it('never labels an unscanned file as clean', () => {
    expect(scanStatusLabel('NOT_SCANNED')).toBe('Not scanned')
    expect(scanStatusLabel('CLEAN')).toBe('Clean')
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
