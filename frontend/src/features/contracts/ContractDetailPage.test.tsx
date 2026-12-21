import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { ContractDetailPage } from './ContractDetailPage'

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    hasPermission: (permission: string) => permission === 'documents:read' || permission === 'contracts:read',
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetch: vi.fn(async (path: string) => {
    if (path.startsWith('/contracts/')) {
      return {
        id: 'c1',
        projectId: 'p1',
        projectNumber: 'P-1',
        projectName: 'Depot',
        contractNumber: 'C-1',
        revisionNumber: 1,
        supersedesContractId: null,
        contractType: 'Item rate',
        currency: 'INR',
        originalValue: '100000.00',
        revisedValue: '100000.00',
        awardDate: '2026-01-15',
        commencementDate: '2026-02-01',
        completionDate: '2026-12-31',
        status: 'ACTIVE',
        updatedAt: '2026-01-01T00:00:00Z',
        version: 1,
      }
    }
    if (path === '/documents/config') {
      return { maxBytes: 1000, allowedExtensions: ['pdf'], scanDisclaimer: 'not scanned' }
    }
    return null
  }),
  apiFetchPage: vi.fn(async () => ({ data: [], meta: null })),
  apiFetchBlob: vi.fn(),
  apiUpload: vi.fn(),
}))

describe('ContractDetailPage', () => {
  it('shows commercial terms and a documents area', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <MemoryRouter initialEntries={['/c1']}>
            <Routes>
              <Route path="/:contractId" element={<ContractDetailPage />} />
            </Routes>
          </MemoryRouter>
        </ToastProvider>
      </QueryClientProvider>,
    )
    expect(await screen.findByText('Depot')).toBeInTheDocument()
    expect(screen.getByText('Documents')).toBeInTheDocument()
    expect(await screen.findByText('No documents yet.')).toBeInTheDocument()
  })
})
