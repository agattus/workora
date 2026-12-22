import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '../../components/ui/button'
import { ConfirmDialog } from '../../components/ui/confirm-dialog'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetch, apiFetchBlob, apiFetchPage, apiUpload } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { DocumentConfig, DocumentRecord } from '../../lib/types'
import { ErrorText, Notice } from '../operations/fields'
import { documentCategoryLabel, formatFileSize, isAllowedDocument, scanStatusLabel } from './documentDisplay'

interface UploadItem {
  id: string
  name: string
  progress: number | null
  error: string | null
  done: boolean
}

export function DocumentPanel({
  entityType,
  entityId,
  canMutate,
  heading = 'Documents',
  categories,
  defaultCategory = 'GENERAL',
}: {
  entityType: 'PROJECT' | 'CONTRACT' | 'SITE' | 'SITE_REPORT' | 'TENDER'
  entityId: string
  canMutate?: boolean
  heading?: string
  categories?: { value: string; label: string }[]
  defaultCategory?: string
}) {
  const { hasPermission } = useAuth()
  const canRead = hasPermission('documents:read')
  const canWrite = canMutate ?? hasPermission('documents:write')
  const toast = useToast()
  const queryClient = useQueryClient()
  const [dragOver, setDragOver] = useState(false)
  const [queue, setQueue] = useState<UploadItem[]>([])
  const [pendingDelete, setPendingDelete] = useState<DocumentRecord | null>(null)
  const [category, setCategory] = useState(defaultCategory)
  const config = useQuery({
    queryKey: ['documents-config'],
    queryFn: () => apiFetch<DocumentConfig>('/documents/config'),
    enabled: canRead,
  })
  const documents = useQuery({
    queryKey: ['documents', entityType, entityId],
    queryFn: () => apiFetchPage<DocumentRecord[]>(`/documents?entityType=${entityType}&entityId=${entityId}&size=50`),
    enabled: canRead && Boolean(entityId),
  })
  const remove = useMutation({
    mutationFn: (id: string) => apiFetch<null>(`/documents/${id}`, { method: 'DELETE' }),
    onSuccess: () => {
      toast.push('Document deleted')
      setPendingDelete(null)
      queryClient.invalidateQueries({ queryKey: ['documents', entityType, entityId] })
      queryClient.invalidateQueries({ queryKey: ['document-library'] })
      if (entityType === 'TENDER') {
        queryClient.invalidateQueries({ queryKey: ['tender-requirements', entityId] })
      }
    },
    onError: (reason: Error) => toast.push(reason.message, 'error'),
  })

  if (!canRead) return null

  async function uploadFiles(fileList: FileList | File[]) {
    const files = Array.from(fileList)
    const allowed = config.data?.allowedExtensions ?? ['pdf', 'xlsx', 'xls', 'docx', 'doc', 'jpg', 'jpeg', 'png']
    const maxBytes = config.data?.maxBytes ?? 25 * 1024 * 1024
    for (const file of files) {
      const id = `${file.name}-${file.size}-${file.lastModified}-${Math.random()}`
      const clientError = isAllowedDocument(file, allowed, maxBytes)
      if (clientError) {
        setQueue((current) => [...current, { id, name: file.name, progress: null, error: clientError, done: true }])
        continue
      }
      setQueue((current) => [...current, { id, name: file.name, progress: 0, error: null, done: false }])
      const body = new FormData()
      body.append('file', file)
      try {
        await apiUpload<DocumentRecord>(
          `/documents?entityType=${entityType}&entityId=${entityId}&category=${encodeURIComponent(category)}`,
          body,
          (percent) => setQueue((current) => current.map((item) => item.id === id ? { ...item, progress: percent } : item)),
        )
        setQueue((current) => current.map((item) => item.id === id ? { ...item, progress: 100, done: true } : item))
        queryClient.invalidateQueries({ queryKey: ['documents', entityType, entityId] })
        queryClient.invalidateQueries({ queryKey: ['document-library'] })
      } catch (error) {
        const message = error instanceof ApiClientError ? error.message : 'Upload failed'
        setQueue((current) => current.map((item) => item.id === id ? { ...item, error: message, done: true } : item))
      }
    }
  }

  async function download(document: DocumentRecord) {
    try {
      const blob = await apiFetchBlob(`/documents/${document.id}/download`)
      const url = URL.createObjectURL(blob)
      const link = window.document.createElement('a')
      link.href = url
      link.download = document.originalFilename
      link.click()
      URL.revokeObjectURL(url)
    } catch (error) {
      toast.push(error instanceof Error ? error.message : 'Unable to download', 'error')
    }
  }

  return (
    <div className="space-y-3">
      <div>
        <h2 className="font-medium">{heading}</h2>
        <p className="text-sm text-slate-600">Files stay on this record. They are not scanned for malware yet.</p>
      </div>
      {documents.isLoading && <Notice>Loading documents…</Notice>}
      {documents.isError && <ErrorText>{documents.error instanceof ApiClientError ? documents.error.message : 'Unable to load documents'}</ErrorText>}
      {canWrite && categories && categories.length > 0 && (
        <select
          className="min-h-11 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
          value={category}
          onChange={(event) => setCategory(event.target.value)}
          aria-label="Document category"
        >
          {categories.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
        </select>
      )}
      {canWrite && (
        <label
          className={`block cursor-pointer rounded-lg border border-dashed px-4 py-6 text-center text-sm ${dragOver ? 'border-brand-blue bg-slate-50' : 'border-slate-300'}`}
          onDragOver={(event) => {
            event.preventDefault()
            setDragOver(true)
          }}
          onDragLeave={() => setDragOver(false)}
          onDrop={(event) => {
            event.preventDefault()
            setDragOver(false)
            if (event.dataTransfer.files.length) void uploadFiles(event.dataTransfer.files)
          }}
        >
          <input
            type="file"
            className="sr-only"
            multiple
            onChange={(event) => {
              if (event.target.files?.length) void uploadFiles(event.target.files)
              event.target.value = ''
            }}
          />
          Drag files here or choose files. PDF, Office, JPG, and PNG. Each file uploads separately.
        </label>
      )}
      {queue.length > 0 && (
        <ul className="space-y-2 text-sm">
          {queue.map((item) => (
            <li key={item.id} className="rounded-lg border border-slate-200 px-3 py-2">
              <p className="font-medium">{item.name}</p>
              {item.error && <p className="text-red-700">{item.error}</p>}
              {!item.error && item.progress != null && <p className="text-slate-600">{item.done ? 'Uploaded' : `Uploading ${item.progress}%`}</p>}
            </li>
          ))}
        </ul>
      )}
      {documents.data?.data.length === 0 && <Notice>No documents yet.</Notice>}
      <ul className="space-y-2">
        {documents.data?.data.map((document) => (
          <li key={document.id} className="flex flex-col gap-2 rounded-lg border border-slate-200 p-3 text-sm sm:flex-row sm:items-center sm:justify-between">
            <div>
              <p className="font-medium">{document.originalFilename}</p>
              <p className="text-slate-600">
                {entityType === 'TENDER' ? documentCategoryLabel(document.category) : document.contentType} · {formatFileSize(document.sizeBytes)} · {new Date(document.uploadedAt).toLocaleString()} · {scanStatusLabel(document.scanStatus)}
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              {document.status === 'ACTIVE' && document.scanStatus !== 'QUARANTINED' && (
                <Button variant="secondary" onClick={() => download(document)}>Download</Button>
              )}
              {canWrite && <Button variant="danger" onClick={() => setPendingDelete(document)}>Delete</Button>}
            </div>
          </li>
        ))}
      </ul>
      <ConfirmDialog
        open={Boolean(pendingDelete)}
        title="Delete this document?"
        description={pendingDelete ? `${pendingDelete.originalFilename} will be removed from this record. The history is kept.` : ''}
        confirmLabel="Delete"
        busy={remove.isPending}
        onCancel={() => setPendingDelete(null)}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete.id)}
      />
    </div>
  )
}
