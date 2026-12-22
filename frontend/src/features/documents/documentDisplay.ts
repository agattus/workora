export const libraryEntityTypes = ['PROJECT', 'CONTRACT', 'SITE', 'SITE_REPORT'] as const

export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

export function scanStatusLabel(status: string): string {
  if (status === 'CLEAN') return 'Clean'
  if (status === 'QUARANTINED') return 'Quarantined'
  if (status === 'PENDING') return 'Scan pending'
  return 'Not scanned'
}

export function entityTypeLabel(entityType: string): string {
  if (entityType === 'PROJECT') return 'Project'
  if (entityType === 'CONTRACT') return 'Contract'
  if (entityType === 'SITE') return 'Site'
  if (entityType === 'SITE_REPORT') return 'Site report'
  return entityType
}

export function entityHref(entityType: string, entityId: string): string | null {
  if (entityType === 'PROJECT') return `/app/projects/${entityId}`
  if (entityType === 'CONTRACT') return `/app/contracts/${entityId}`
  if (entityType === 'SITE') return `/app/sites/${entityId}`
  if (entityType === 'SITE_REPORT') return `/app/daily-reports/${entityId}`
  return null
}

export function fileTypeLabel(filename: string, contentType: string): string {
  const name = filename.split(/[/\\]/).pop() ?? ''
  if (name.includes('.')) {
    return name.slice(name.lastIndexOf('.') + 1).toUpperCase()
  }
  if (contentType === 'application/pdf') return 'PDF'
  if (contentType === 'image/png') return 'PNG'
  if (contentType === 'image/jpeg') return 'JPG'
  return contentType
}

export function isAllowedDocument(file: File, allowedExtensions: string[], maxBytes: number): string | null {
  const name = file.name.split(/[/\\]/).pop() ?? ''
  const extension = name.includes('.') ? name.slice(name.lastIndexOf('.') + 1).toLowerCase() : ''
  if (!allowedExtensions.includes(extension)) {
    return 'This file type is not supported'
  }
  if (file.size > maxBytes) {
    return 'This file is larger than the allowed upload size'
  }
  return null
}
