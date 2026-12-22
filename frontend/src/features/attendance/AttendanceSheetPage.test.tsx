import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { apiFetch, apiFetchPage } from '../../lib/api'
import type { AttendanceSheetRecord } from '../../lib/types'
import { AttendanceSheetPage } from './AttendanceSheetPage'

afterEach(() => cleanup())

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'OWNER', membershipId: 'm1' },
    hasPermission: (permission: string) => (
      permission === 'attendance:read'
      || permission === 'attendance:submit'
      || permission === 'attendance:review'
      || permission === 'workforce:read'
    ),
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetch: vi.fn(),
  apiFetchPage: vi.fn(),
}))

const fetchMock = vi.mocked(apiFetch)
const fetchPageMock = vi.mocked(apiFetchPage)

function sheet(overrides: Partial<AttendanceSheetRecord> = {}): AttendanceSheetRecord {
  return {
    id: 'a1',
    siteId: 's1',
    siteCode: 'YA-1',
    siteName: 'Yard A',
    projectId: 'p1',
    projectNumber: 'P-1',
    projectName: 'Depot',
    attendanceDate: '2026-12-21',
    status: 'DRAFT',
    summary: {
      attendanceSheetId: 'a1',
      attendanceStatus: 'DRAFT',
      presentCount: 1,
      absentCount: 0,
      halfDayCount: 0,
      leaveCount: 0,
      effectiveHeadcount: 1,
      source: 'ATTENDANCE_SHEET',
    },
    entries: [
      {
        workerId: 'w1',
        workerCode: 'W-100',
        fullName: 'Ravi Kumar',
        employmentType: 'CONTRACTOR',
        workerStatus: 'ACTIVE',
        status: 'ABSENT',
        remarks: null,
      },
    ],
    submittedAt: null,
    submittedByMembershipId: null,
    submittedByName: null,
    reviewedAt: null,
    reviewedByMembershipId: null,
    reviewedByName: null,
    reviewNote: null,
    lastReturnedAt: null,
    lastReturnedByMembershipId: null,
    lastReturnedByName: null,
    lastReturnNote: null,
    returnHistory: [],
    createdByMembershipId: 'm1',
    createdByName: 'Sue',
    updatedAt: '2026-12-21T09:00:00Z',
    version: 1,
    ...overrides,
  }
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter initialEntries={['/a1']}>
          <Routes>
            <Route path="/:attendanceId" element={<AttendanceSheetPage />} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  fetchMock.mockReset()
  fetchPageMock.mockReset()
})

describe('AttendanceSheetPage', () => {
  it('marks every worker present then saves the sheet', async () => {
    const current = sheet()
    fetchMock.mockImplementation(async (path: string, init?: RequestInit) => {
      if (path === '/attendance/a1' && init?.method === 'PATCH') {
        const body = JSON.parse(String(init.body)) as { entries: { status: string }[]; version: number }
        expect(body.entries[0].status).toBe('PRESENT')
        expect(body.version).toBe(1)
        Object.assign(current, { version: 2, entries: [{ ...current.entries[0], status: 'PRESENT' }] })
        return { ...current }
      }
      return { ...current }
    })
    fetchPageMock.mockResolvedValue({ data: [], meta: null })
    renderPage()
    expect(await screen.findByText('Ravi Kumar')).toBeInTheDocument()
    expect(screen.getByText(/W-100/)).toBeInTheDocument()
    expect(screen.getByText(/Contractor/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Mark all present' }))
    await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))
    await waitFor(() => expect(fetchMock.mock.calls.some((call) => call[1]?.method === 'PATCH')).toBe(true))
  })

  it('adds a searched worker without exposing a membership id', async () => {
    fetchMock.mockResolvedValue(sheet({ entries: [] }))
    fetchPageMock.mockResolvedValue({
      data: [{
        id: 'w2',
        workerCode: 'W-200',
        fullName: 'Meera Shah',
        employmentType: 'EMPLOYEE',
        status: 'ACTIVE',
        membershipId: 'secret-membership',
        membershipName: 'Meera Login',
        membershipEmail: 'meera@example.com',
      }],
      meta: null,
    })
    renderPage()
    await userEvent.type(await screen.findByLabelText('Search workers'), 'Meera')
    expect(await screen.findByText('Meera Shah')).toBeInTheDocument()
    expect(screen.queryByText('secret-membership')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: /Add/ }))
    expect(screen.getAllByText('Meera Shah').length).toBeGreaterThan(0)
  })
})
