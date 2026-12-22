import { useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { Button } from '../../components/ui/button'
import { Card } from '../../components/ui/card'
import { Input } from '../../components/ui/input'
import { useToast } from '../../components/Toast'
import { ApiClientError, apiFetchBlob, apiFetchPage } from '../../lib/api'
import { useAuth } from '../../lib/auth'
import type { DocumentRecord, ProjectRecord } from '../../lib/types'
import { ErrorText, Notice } from '../operations/fields'
import {
  entityHref,
  entityTypeLabel,
  fileTypeLabel,
  formatFileSize,
  libraryEntityTypes,
  scanStatusLabel,
} from './documentDisplay'

export function DocumentsPage() {
  const { hasPermission } = useAuth()
  const toast = useToast()
  const canReadProjects = hasPermission('projects:read')
  const canReadTenders = hasPermission('tenders:read')
  const visibleEntityTypes = libraryEntityTypes.filter((item) => item !== 'TENDER' || canReadTenders)
  const [search, setSearch] = useState('')
  const [debouncedSearch, setDebouncedSearch] = useState('')
  const [entityType, setEntityType] = useState('')
  const [projectId, setProjectId] = useState('')
  const [uploadedFrom, setUploadedFrom] = useState('')
  const [uploadedTo, setUploadedTo] = useState('')
  const [sort, setSort] = useState('newest')
  const [page, setPage] = useState(0)

  useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedSearch(search.trim()), 300)
    return () => window.clearTimeout(timer)
  }, [search])

  const filtersActive = Boolean(search || entityType || projectId || uploadedFrom || uploadedTo || sort !== 'newest')
  const effectiveProjectId = entityType === 'TENDER' ? '' : projectId
  const documents = useQuery({
    queryKey: ['document-library', debouncedSearch, entityType, effectiveProjectId, uploadedFrom, uploadedTo, sort, page],
    queryFn: () => {
      const params = new URLSearchParams({ page: String(page), size: '20', sort })
      if (debouncedSearch) params.set('q', debouncedSearch)
      if (entityType) params.set('entityType', entityType)
      if (effectiveProjectId) params.set('projectId', effectiveProjectId)
      if (uploadedFrom) params.set('uploadedFrom', uploadedFrom)
      if (uploadedTo) params.set('uploadedTo', uploadedTo)
      return apiFetchPage<DocumentRecord[]>(`/documents?${params}`)
    },
  })
  const projects = useQuery({
    queryKey: ['projects', 'document-library'],
    queryFn: () => apiFetchPage<ProjectRecord[]>('/projects?page=0&size=100'),
    enabled: canReadProjects,
  })
  const meta = documents.data?.meta
  const total = meta?.totalElements ?? 0
  const totalPages = meta?.totalPages ?? 0
  const rows = documents.data?.data ?? []

  function clearFilters() {
    setSearch('')
    setDebouncedSearch('')
    setEntityType('')
    setProjectId('')
    setUploadedFrom('')
    setUploadedTo('')
    setSort('newest')
    setPage(0)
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
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-brand-text">Documents</h1>
        <p className="mt-1 text-sm text-slate-600">
          Manage your company&apos;s project, contract, site, and tender documents.
        </p>
        {!documents.isError && !documents.isLoading && (
          <p className="mt-1 text-sm text-slate-600">{total} {total === 1 ? 'document' : 'documents'}</p>
        )}
      </div>
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
        <Input
          value={search}
          onChange={(event) => { setSearch(event.target.value); setPage(0) }}
          placeholder="Search by document name"
          aria-label="Search documents"
          className="min-h-11"
        />
        <select
          className="min-h-11 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
          value={entityType}
          onChange={(event) => { setEntityType(event.target.value); setPage(0) }}
          aria-label="Filter document category"
        >
          <option value="">All categories</option>
          {visibleEntityTypes.map((item) => <option key={item} value={item}>{entityTypeLabel(item)}</option>)}
        </select>
        {canReadProjects && entityType !== 'TENDER' && (
          <select
            className="min-h-11 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
            value={projectId}
            onChange={(event) => { setProjectId(event.target.value); setPage(0) }}
            aria-label="Filter project"
          >
            <option value="">All projects</option>
            {projects.data?.data.map((project) => (
              <option key={project.id} value={project.id}>{project.projectNumber} · {project.name}</option>
            ))}
          </select>
        )}
        <Input type="date" value={uploadedFrom} onChange={(event) => { setUploadedFrom(event.target.value); setPage(0) }} aria-label="Uploaded from" className="min-h-11" />
        <Input type="date" value={uploadedTo} onChange={(event) => { setUploadedTo(event.target.value); setPage(0) }} aria-label="Uploaded to" className="min-h-11" />
        <select
          className="min-h-11 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm"
          value={sort}
          onChange={(event) => { setSort(event.target.value); setPage(0) }}
          aria-label="Sort documents"
        >
          <option value="newest">Newest first</option>
          <option value="oldest">Oldest first</option>
        </select>
      </div>
      {filtersActive && (
        <Button variant="secondary" className="min-h-11" onClick={clearFilters}>Clear filters</Button>
      )}
      {documents.isLoading && <Notice>Loading documents…</Notice>}
      {documents.isError && (
        <ErrorText>{documents.error instanceof ApiClientError ? documents.error.message : 'Unable to load documents.'}</ErrorText>
      )}
      {!documents.isError && !documents.isLoading && rows.length === 0 && (
        <Notice>
          {filtersActive
            ? 'No documents match this search.'
            : 'No documents yet. Upload files from a project, contract, site, daily report, or tender.'}
        </Notice>
      )}
      {rows.length > 0 && (
        <>
          <div className="hidden overflow-x-auto md:block">
            <table className="min-w-full text-left text-sm">
              <caption className="sr-only">Company documents you can access</caption>
              <thead>
                <tr className="border-b border-slate-200 text-xs font-medium uppercase tracking-wide text-slate-500">
                  <th className="py-2 pr-3">File</th>
                  <th className="py-2 pr-3">Type</th>
                  <th className="py-2 pr-3">Size</th>
                  <th className="py-2 pr-3">Category</th>
                  <th className="py-2 pr-3">Project</th>
                  <th className="py-2 pr-3">Related record</th>
                  <th className="py-2 pr-3">Uploaded by</th>
                  <th className="py-2 pr-3">Uploaded</th>
                  <th className="py-2 pr-3">Scan</th>
                  <th className="py-2"> </th>
                </tr>
              </thead>
              <tbody>
                {rows.map((document) => (
                  <tr key={document.id} className="border-b border-slate-100">
                    <td className="py-3 pr-3 font-medium text-brand-text">{document.originalFilename}</td>
                    <td className="py-3 pr-3 text-slate-600">{fileTypeLabel(document.originalFilename, document.contentType)}</td>
                    <td className="py-3 pr-3 text-slate-600">{formatFileSize(document.sizeBytes)}</td>
                    <td className="py-3 pr-3 text-slate-600">{entityTypeLabel(document.entityType)}</td>
                    <td className="py-3 pr-3">{projectLink(document)}</td>
                    <td className="py-3 pr-3">{relatedLink(document)}</td>
                    <td className="py-3 pr-3 text-slate-600">{document.uploadedByName}</td>
                    <td className="py-3 pr-3 text-slate-600">{new Date(document.uploadedAt).toLocaleString()}</td>
                    <td className="py-3 pr-3 text-slate-600">{scanStatusLabel(document.scanStatus)}</td>
                    <td className="py-3">
                      {document.status === 'ACTIVE' && document.scanStatus !== 'QUARANTINED' && (
                        <Button variant="secondary" onClick={() => download(document)}>Download</Button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="grid gap-3 md:hidden">
            {rows.map((document) => (
              <Card key={document.id} className="space-y-2 p-4">
                <p className="font-medium text-brand-text">{document.originalFilename}</p>
                <p className="text-sm text-slate-600">
                  {fileTypeLabel(document.originalFilename, document.contentType)} · {formatFileSize(document.sizeBytes)} · {entityTypeLabel(document.entityType)} · {scanStatusLabel(document.scanStatus)}
                </p>
                <p className="text-sm text-slate-600">{projectLink(document)}</p>
                <p className="text-sm text-slate-600">{relatedLink(document)}</p>
                <p className="text-sm text-slate-600">
                  {document.uploadedByName} · {new Date(document.uploadedAt).toLocaleString()}
                </p>
                {document.status === 'ACTIVE' && document.scanStatus !== 'QUARANTINED' && (
                  <Button variant="secondary" className="min-h-11" onClick={() => download(document)}>Download</Button>
                )}
              </Card>
            ))}
          </div>
        </>
      )}
      {totalPages > 1 && (
        <div className="flex items-center justify-between gap-3">
          <Button variant="secondary" className="min-h-11" disabled={page <= 0} onClick={() => setPage((current) => Math.max(0, current - 1))}>Previous</Button>
          <p className="text-sm text-slate-600">Page {page + 1} of {totalPages}</p>
          <Button variant="secondary" className="min-h-11" disabled={page + 1 >= totalPages} onClick={() => setPage((current) => current + 1)}>Next</Button>
        </div>
      )}
    </div>
  )
}

function projectLink(document: DocumentRecord) {
  if (!document.projectId) return '—'
  const label = [document.projectNumber, document.projectName].filter(Boolean).join(' · ') || 'Project'
  return <Link to={`/app/projects/${document.projectId}`} className="text-brand-blue hover:underline">{label}</Link>
}

function relatedLink(document: DocumentRecord) {
  const href = entityHref(document.entityType, document.entityId)
  const label = document.relatedName || entityTypeLabel(document.entityType)
  if (!href) return label
  return <Link to={href} className="text-brand-blue hover:underline">{label}</Link>
}
