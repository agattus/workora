import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { apiFetchBlob, apiFetchPage } from '../../lib/api'
import { DocumentsPage } from './DocumentsPage'

afterEach(() => cleanup())

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'PROJECT_MANAGER', membershipId: 'me' },
    hasPermission: (permission: string) => permission === 'documents:read' || permission === 'projects:read',
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetchBlob: vi.fn(async () => new Blob(['pdf'])),
  apiFetchPage: vi.fn(async (path: string) => {
    if (path.startsWith('/projects')) {
      return { data: [{ id: 'p1', projectNumber: 'P-1', name: 'Depot' }], meta: null }
    }
    return {
      data: [
        {
          id: 'd1',
          originalFilename: 'award.pdf',
          contentType: 'application/pdf',
          sizeBytes: 2048,
          category: 'CONTRACT',
          entityType: 'CONTRACT',
          entityId: 'c1',
          uploadedByName: 'Asha Rao',
          uploadedAt: '2026-12-21T10:00:00Z',
          status: 'ACTIVE',
          scanStatus: 'NOT_SCANNED',
          versionNumber: 1,
          projectId: 'p1',
          projectName: 'Depot',
          projectNumber: 'P-1',
          relatedName: 'C-100',
        },
      ],
      meta: { page: 0, size: 20, totalElements: 21, totalPages: 2 },
    }
  }),
}))

describe('DocumentsPage', () => {
  it('renders the library list, related links, pagination, and download', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <MemoryRouter>
            <DocumentsPage />
          </MemoryRouter>
        </ToastProvider>
      </QueryClientProvider>,
    )

    expect(await screen.findAllByText('award.pdf')).not.toHaveLength(0)
    expect(screen.getByRole('heading', { name: 'Documents' })).toBeInTheDocument()
    expect(screen.getByText(/Manage your company's project, contract, site, and tender documents/)).toBeInTheDocument()
    expect(screen.getByText('21 documents')).toBeInTheDocument()
    expect(screen.getAllByText('Not scanned').length).toBeGreaterThan(0)
    expect(screen.queryByText(/^Clean$/)).not.toBeInTheDocument()
    expect(screen.getAllByRole('link', { name: 'P-1 · Depot' })[0]).toHaveAttribute('href', '/app/projects/p1')
    expect(screen.getAllByRole('link', { name: 'C-100' })[0]).toHaveAttribute('href', '/app/contracts/c1')
    expect(screen.getByText('Page 1 of 2')).toBeInTheDocument()
    expect(screen.queryByText('Choose files')).not.toBeInTheDocument()
    expect(screen.queryByText(/Coming Soon/i)).not.toBeInTheDocument()

    await userEvent.click(screen.getAllByRole('button', { name: 'Download' })[0])
    expect(apiFetchBlob).toHaveBeenCalledWith('/documents/d1/download')

    await userEvent.selectOptions(screen.getByLabelText('Filter document category'), 'SITE_REPORT')
    expect(apiFetchPage).toHaveBeenCalledWith(expect.stringContaining('entityType=SITE_REPORT'))
  })
})
