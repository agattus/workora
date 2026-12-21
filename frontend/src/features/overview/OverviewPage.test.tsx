import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { OverviewPage } from './OverviewPage'

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { fullName: 'Asha Rao' },
    hasPermission: () => true,
  }),
}))

vi.mock('../../lib/api', () => ({
  apiFetch: vi.fn(async () => ({
    companyName: 'Northline Works',
    activeMembers: 2,
    pendingInvitations: 1,
    profileCompletenessPercent: 31,
    companyProfileComplete: false,
    incompleteFields: [
      { key: 'logo', label: 'Company logo' },
      { key: 'city', label: 'City' },
    ],
    onboarding: [
      {
        id: 'complete_company_profile',
        title: 'Complete company profile',
        description: 'Add the legal address, contact details, tax registration, and logo.',
        complete: false,
        href: '/app/settings/company',
      },
    ],
    recentActivity: [],
  })),
}))

describe('OverviewPage', () => {
  it('renders API metrics, incomplete fields, checklist links, and an activity empty state', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <OverviewPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText('Northline Works')).toBeInTheDocument()
    expect(screen.getByText('Active people').parentElement).toHaveTextContent('2')
    expect(screen.getByText('31%')).toBeInTheDocument()
    expect(screen.getByText('Company logo')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Complete company profile/i })).toHaveAttribute('href', '/app/settings/company')
    expect(screen.getByText('No activity recorded yet')).toBeInTheDocument()
  })
})
