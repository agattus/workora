import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { WorkforcePage } from './WorkforcePage'

afterEach(() => cleanup())

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'SITE_SUPERVISOR', membershipId: 'me' },
    hasPermission: (permission: string) => permission === 'workforce:read',
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetch: vi.fn(),
  apiFetchPage: vi.fn(async () => ({
    data: [],
    meta: { page: 0, size: 20, totalElements: 0, totalPages: 0 },
  })),
}))

describe('WorkforcePage empty state', () => {
  it('shows an empty directory without a create form for read-only users', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <MemoryRouter>
            <WorkforcePage />
          </MemoryRouter>
        </ToastProvider>
      </QueryClientProvider>,
    )
    expect(await screen.findByText('No workers yet.')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'New worker' })).not.toBeInTheDocument()
  })
})
