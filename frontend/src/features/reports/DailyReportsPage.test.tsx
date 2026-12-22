import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { DailyReportsPage } from './DailyReportsPage'

afterEach(() => cleanup())

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'PROJECT_MANAGER', membershipId: 'me' },
    hasPermission: (permission: string) => permission === 'reports:read',
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetchPage: vi.fn(async () => ({
    data: [
      {
        id: 'r1',
        siteId: 's1',
        siteCode: 'YA-1',
        siteName: 'Yard A',
        projectId: 'p1',
        projectNumber: 'P-1',
        projectName: 'Depot',
        reportDate: '2026-12-21',
        status: 'SUBMITTED',
        submittedByName: 'Sue',
      },
    ],
    meta: { page: 0, size: 20, totalElements: 21, totalPages: 2 },
  })),
}))

describe('DailyReportsPage', () => {
  it('renders report cards and pagination instead of an empty list', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <DailyReportsPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )
    expect(await screen.findByText(/Yard A/)).toBeInTheDocument()
    expect(screen.getByText(/21 Dec 2026/)).toBeInTheDocument()
    expect(screen.getByText(/Submitted by Sue/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Yard A/ })).toHaveAttribute('href', '/app/daily-reports/r1')
    expect(screen.getByText('Page 1 of 2')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Next' })).toBeEnabled()
    await userEvent.click(screen.getByRole('button', { name: 'Next' }))
  })
})
