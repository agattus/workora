import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { TendersPage } from './TendersPage'

afterEach(() => cleanup())

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'PROJECT_MANAGER', membershipId: 'me' },
    hasPermission: (permission: string) => permission === 'tenders:read' || permission === 'tenders:write' || permission === 'tenders:manage_status',
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetch: vi.fn(),
  apiFetchPage: vi.fn(async () => ({
    data: [
      {
        id: 't1',
        tenderReference: 'NIT-100',
        title: 'Depot electrical package',
        issuingOrganization: 'Northern Railway',
        location: 'Delhi',
        industry: 'RAILWAY',
        tenderType: 'OPEN',
        currency: 'INR',
        estimatedValue: '250000.50',
        submissionDeadline: '2026-02-01',
        status: 'DRAFT',
        updatedAt: '2026-01-01T00:00:00Z',
        version: 0,
      },
    ],
    meta: { page: 0, size: 20, totalElements: 21, totalPages: 2 },
  })),
}))

describe('TendersPage', () => {
  it('renders tender cards, deadline, value, and pagination', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <MemoryRouter>
            <TendersPage />
          </MemoryRouter>
        </ToastProvider>
      </QueryClientProvider>,
    )
    expect(await screen.findByText('Depot electrical package')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Depot electrical package' })).toHaveAttribute('href', '/app/tenders/t1')
    expect(screen.getByText(/NIT-100/)).toBeInTheDocument()
    expect(screen.getByText(/Northern Railway/)).toBeInTheDocument()
    expect(screen.getByText(/INR 250000.50/)).toBeInTheDocument()
    expect(screen.getByText(/1 Feb 2026/)).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'New tender' })).toBeInTheDocument()
    expect(screen.getByText('Page 1 of 2')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Next' }))
  })
})
