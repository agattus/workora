import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { SiteDetailPage } from './SiteDetailPage'

afterEach(() => cleanup())

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'OWNER', membershipId: 'm1' },
    hasPermission: () => true,
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetch: vi.fn(async (path: string) => {
    if (path.startsWith('/sites/s1/assignments')) {
      return path.includes('current=false')
        ? [{ id: 'old', fullName: 'Sue', assignment: 'MEMBER', current: false, endReason: 'ROLE_CHANGED', email: 'sue@example.com' }]
        : [{ id: 'cur', fullName: 'Sue', assignment: 'SUPERVISOR', current: true, email: 'sue@example.com' }]
    }
    if (path === '/documents/config') {
      return { maxBytes: 1000, allowedExtensions: ['pdf'], scanDisclaimer: 'not scanned' }
    }
    return {
      id: 's1',
      projectId: 'p1',
      projectNumber: 'P-1',
      projectName: 'Depot',
      name: 'Yard A',
      siteCode: 'YA-1',
      description: 'Platform work',
      addressLine1: '12 Site Road',
      addressLine2: null,
      city: 'Pune',
      state: null,
      postalCode: null,
      country: 'India',
      locationLabel: 'km 12',
      latitude: 18.5,
      longitude: 73.8,
      status: 'ACTIVE',
      startDate: '2026-01-15',
      expectedCompletionDate: '2026-12-31',
      currentAssignments: [],
      updatedAt: '2026-01-01T00:00:00Z',
      version: 1,
    }
  }),
  apiFetchPage: vi.fn(async (path: string) => {
    if (path.startsWith('/members')) return { data: [{ membershipId: 'm2', fullName: 'Eli' }], meta: null }
    return { data: [], meta: null }
  }),
  apiFetchBlob: vi.fn(),
  apiUpload: vi.fn(),
}))

describe('SiteDetailPage', () => {
  it('shows site details, assignment history disclosure, and documents', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <MemoryRouter initialEntries={['/s1']}>
            <Routes>
              <Route path="/:siteId" element={<SiteDetailPage />} />
            </Routes>
          </MemoryRouter>
        </ToastProvider>
      </QueryClientProvider>,
    )
    expect(await screen.findByText('Yard A')).toBeInTheDocument()
    expect(screen.getByText(/P-1/)).toBeInTheDocument()
    expect(screen.getByText('Attendance')).toBeInTheDocument()
    expect(screen.getByText('Daily site reports')).toBeInTheDocument()
    expect(screen.getByText('No daily reports yet.')).toBeInTheDocument()
    expect(screen.queryByText(/ROLE_CHANGED/)).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Assignment history' }))
    expect(await screen.findByText(/ROLE_CHANGED/)).toBeInTheDocument()
  })
})
