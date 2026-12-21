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
