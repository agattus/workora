import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AttendancePage } from './AttendancePage'

afterEach(() => cleanup())

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'PROJECT_MANAGER', membershipId: 'me' },
    hasPermission: (permission: string) => permission === 'attendance:read',
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetchPage: vi.fn(async () => ({
    data: [
      {
        id: 'a1',
        siteId: 's1',
        siteCode: 'YA-1',
        siteName: 'Yard A',
        projectId: 'p1',
        projectNumber: 'P-1',
        projectName: 'Depot',
        attendanceDate: '2026-12-21',
        status: 'SUBMITTED',
        submittedByName: 'Sue',
        summary: {
          attendanceSheetId: 'a1',
          attendanceStatus: 'SUBMITTED',
          presentCount: 2,
          absentCount: 1,
          halfDayCount: 1,
          leaveCount: 0,
          effectiveHeadcount: 2.5,
          source: 'ATTENDANCE_SHEET',
        },
      },
    ],
    meta: { page: 0, size: 20, totalElements: 21, totalPages: 2 },
  })),
}))

describe('AttendancePage', () => {
  it('renders attendance cards and pagination instead of an empty list', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <AttendancePage />
        </MemoryRouter>
      </QueryClientProvider>,
    )
    expect(await screen.findByText(/Yard A/)).toBeInTheDocument()
    expect(screen.getByText(/21 Dec 2026/)).toBeInTheDocument()
    expect(screen.getByText(/Submitted by Sue/)).toBeInTheDocument()
    expect(screen.getByText(/Effective 2.5/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Next' })).toBeEnabled()
  })
})
