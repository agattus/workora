import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { DocumentsPage } from './DocumentsPage'

afterEach(() => cleanup())

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'SITE_SUPERVISOR', membershipId: 'me' },
    hasPermission: (permission: string) => permission === 'documents:read' || permission === 'projects:read',
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetchBlob: vi.fn(),
  apiFetchPage: vi.fn(async (path: string) => {
    if (path.startsWith('/projects')) {
      return { data: [], meta: null }
    }
    return { data: [], meta: { page: 0, size: 20, totalElements: 0, totalPages: 0 } }
  }),
}))

describe('DocumentsPage empty state', () => {
  it('guides people to upload from existing records and does not add a central uploader', async () => {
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
    expect(await screen.findByText(/No documents yet. Upload files from a project, contract, site, daily report, or tender./)).toBeInTheDocument()
    expect(screen.getByText('0 documents')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Download' })).not.toBeInTheDocument()
    expect(screen.queryByText(/Coming Soon/i)).not.toBeInTheDocument()
    expect(document.querySelector('input[type="file"]')).not.toBeInTheDocument()
  })
})
