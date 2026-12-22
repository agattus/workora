import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { WorkforcePage } from './WorkforcePage'

afterEach(() => cleanup())

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'PROJECT_MANAGER', membershipId: 'me' },
    hasPermission: (permission: string) => permission === 'workforce:read' || permission === 'workforce:write' || permission === 'members:read',
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetch: vi.fn(),
  apiFetchPage: vi.fn(async (path: string) => {
    if (path.startsWith('/members')) {
      return { data: [{ membershipId: 'm2', fullName: 'Eli', email: 'eli@example.com' }], meta: null }
    }
    return {
      data: [
        {
          id: 'w1',
          workerCode: 'W-100',
          fullName: 'Ravi Kumar',
          phone: '9990001111',
          email: 'ravi@example.com',
          designation: 'Jointer',
          employmentType: 'CONTRACTOR',
          status: 'ACTIVE',
          joiningDate: '2026-01-15',
          membershipId: 'm2',
          membershipName: 'Eli',
          membershipEmail: 'eli@example.com',
          notes: null,
          updatedAt: '2026-01-01T00:00:00Z',
          version: 0,
        },
      ],
      meta: { page: 0, size: 20, totalElements: 21, totalPages: 2 },
    }
  }),
}))

describe('WorkforcePage', () => {
  it('renders worker cards and pagination instead of an empty list', async () => {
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
    expect(await screen.findByText('Ravi Kumar')).toBeInTheDocument()
    expect(screen.getByText(/W-100/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Ravi Kumar/ })).toHaveAttribute('href', '/app/workforce/w1')
    expect(screen.getByRole('link', { name: /Eli · eli@example.com/ })).toBeInTheDocument()
    expect(screen.queryByText('m2')).not.toBeInTheDocument()
    expect(screen.getByText('Page 1 of 2')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Next' })).toBeEnabled()
    expect(screen.getByRole('heading', { name: 'New worker' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Next' }))
  })
})
