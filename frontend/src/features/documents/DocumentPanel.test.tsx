import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { DocumentPanel } from './DocumentPanel'

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    hasPermission: (permission: string) => permission === 'documents:read' || permission === 'documents:write',
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetch: vi.fn(async (path: string) => {
    if (path === '/documents/config') {
      return { maxBytes: 1000, allowedExtensions: ['pdf', 'png'], scanDisclaimer: 'not scanned' }
    }
    return null
  }),
  apiFetchPage: vi.fn(async () => ({
    data: [
      {
        id: 'd1',
        originalFilename: 'award.pdf',
        contentType: 'application/pdf',
        sizeBytes: 2048,
        category: 'CONTRACT',
        entityType: 'PROJECT',
        entityId: 'p1',
        uploadedByName: 'Asha Rao',
        uploadedAt: '2026-01-15T10:00:00Z',
        status: 'ACTIVE',
        scanStatus: 'NOT_SCANNED',
        versionNumber: 1,
      },
    ],
    meta: null,
  })),
  apiFetchBlob: vi.fn(),
  apiUpload: vi.fn(async () => ({
    id: 'd2',
    originalFilename: 'site.png',
    contentType: 'image/png',
    sizeBytes: 10,
    category: 'GENERAL',
    entityType: 'PROJECT',
    entityId: 'p1',
    uploadedByName: 'Asha Rao',
    uploadedAt: '2026-01-15T10:00:00Z',
    status: 'ACTIVE',
    scanStatus: 'NOT_SCANNED',
    versionNumber: 1,
  })),
}))

describe('DocumentPanel', () => {
  it('lists documents, shows not scanned, and reports a rejected file separately', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <DocumentPanel entityType="PROJECT" entityId="p1" />
        </ToastProvider>
      </QueryClientProvider>,
    )

    expect(await screen.findByText('award.pdf')).toBeInTheDocument()
    expect(screen.getByText(/application\/pdf/)).toBeInTheDocument()
    expect(screen.getByText(/Not scanned/)).toBeInTheDocument()
    expect(screen.queryByText(/^Clean$/)).not.toBeInTheDocument()

    const input = document.querySelector('input[type="file"]') as HTMLInputElement
    const bad = new File(['mz'], 'payload.exe', { type: 'application/octet-stream' })
    await userEvent.upload(input, bad)
    expect(await screen.findByText('This file type is not supported')).toBeInTheDocument()
    expect(screen.getByText('payload.exe')).toBeInTheDocument()
  })
})
