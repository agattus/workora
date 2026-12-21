import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { SitesPage } from './SitesPage'

afterEach(() => cleanup())

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'PROJECT_MANAGER', membershipId: 'me' },
    hasPermission: (permission: string) => permission === 'sites:read',
  }),
}))

vi.mock('../../lib/api', () => ({
  apiFetchPage: vi.fn(async () => ({
    data: [
      {
        id: 's1',
        projectId: 'p1',
        projectNumber: 'P-1',
        projectName: 'Depot',
        name: 'Yard A',
        siteCode: 'YA-1',
        description: null,
        addressLine1: null,
        addressLine2: null,
        city: 'Pune',
        state: null,
        postalCode: null,
        country: 'India',
        locationLabel: null,
        latitude: null,
        longitude: null,
        status: 'ACTIVE',
        startDate: '2026-01-15',
        expectedCompletionDate: '2026-12-31',
        currentAssignments: [
          { assignmentId: 'a1', membershipId: 'me', fullName: 'Pat', assignment: 'SUPERVISOR' },
        ],
        updatedAt: '2026-01-01T00:00:00Z',
        version: 0,
      },
    ],
    meta: null,
  })),
}))

describe('SitesPage', () => {
  it('renders site cards with dates and a your-site marker', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <SitesPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )
    expect(await screen.findByText('Yard A')).toBeInTheDocument()
    expect(screen.getByText(/15 Jan 2026/)).toBeInTheDocument()
    expect(screen.getByText('Your site')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Yard A/ })).toHaveAttribute('href', '/app/sites/s1')
  })
})
