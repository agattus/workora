import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { apiFetch } from '../../lib/api'
import type { DailySiteReportRecord } from '../../lib/types'
import { DailyReportDetailPage } from './DailyReportDetailPage'

afterEach(() => cleanup())

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'OWNER', membershipId: 'm1' },
    hasPermission: (permission: string) => permission === 'reports:read' || permission === 'reports:submit' || permission === 'reports:review' || permission === 'documents:read',
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetch: vi.fn(),
  apiFetchPage: vi.fn(async () => ({ data: [], meta: null })),
  apiFetchBlob: vi.fn(),
  apiUpload: vi.fn(),
}))

const fetchMock = vi.mocked(apiFetch)

function report(overrides: Partial<DailySiteReportRecord> = {}): DailySiteReportRecord {
  return {
    id: 'r1',
    siteId: 's1',
    siteCode: 'YA-1',
    siteName: 'Yard A',
    projectId: 'p1',
    projectNumber: 'P-1',
    projectName: 'Depot',
    reportDate: '2026-12-21',
    status: 'DRAFT',
    weather: 'Clear',
    workDone: 'Poured footings',
    plannedNextDay: 'Cure',
    issues: null,
    safetyNotes: 'PPE on',
    labourCount: 12,
    staffCount: 2,
    visitorCount: 0,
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
        <MemoryRouter initialEntries={['/r1']}>
          <Routes>
            <Route path="/:reportId" element={<DailyReportDetailPage />} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

async function confirmSubmit() {
  await userEvent.click(screen.getByRole('button', { name: 'Submit report' }))
  await userEvent.click(screen.getByRole('button', { name: 'Submit' }))
}

beforeEach(() => {
  fetchMock.mockReset()
})

describe('DailyReportDetailPage', () => {
  it('shows submitted diary and review actions without an edit form', async () => {
    fetchMock.mockImplementation(async (path: string) => {
      if (path === '/documents/config') {
        return { maxBytes: 1000, allowedExtensions: ['pdf'], scanDisclaimer: 'not scanned' }
      }
      return report({
        status: 'SUBMITTED',
        submittedAt: '2026-12-21T10:00:00Z',
        submittedByName: 'Sue',
      })
    })
    renderPage()
    expect(await screen.findByText(/Yard A/)).toBeInTheDocument()
    expect(screen.getByText('Poured footings')).toBeInTheDocument()
    expect(screen.getByText(/Submitted by Sue/)).toBeInTheDocument()
    expect(screen.getByText('Named attendance')).toBeInTheDocument()
    expect(screen.getByText(/No named attendance sheet/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Mark reviewed' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Return report' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save draft' })).not.toBeInTheDocument()
  })

  it('shows named attendance separately from manual headcount', async () => {
    fetchMock.mockImplementation(async (path: string) => {
      if (path === '/documents/config') {
        return { maxBytes: 1000, allowedExtensions: ['pdf'], scanDisclaimer: 'not scanned' }
      }
      return report({
        status: 'REVIEWED',
        labourCount: 12,
        attendanceSummary: {
          attendanceSheetId: 'a1',
          attendanceStatus: 'SUBMITTED',
          presentCount: 2,
          absentCount: 1,
          halfDayCount: 1,
          leaveCount: 0,
          effectiveHeadcount: 2.5,
          source: 'ATTENDANCE_SHEET',
        },
      })
    })
    renderPage()
    expect(await screen.findByText(/Manual headcount 12/)).toBeInTheDocument()
    expect(screen.getByText('Named attendance')).toBeInTheDocument()
    expect(screen.getByText('Effective headcount')).toBeInTheDocument()
    expect(screen.getByText('2.5')).toBeInTheDocument()
    expect(screen.getByText(/does not overwrite the manual headcount/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open attendance sheet' })).toHaveAttribute('href', '/app/attendance/a1')
  })

  it('saves the latest narrative then submits with the updated version', async () => {
    const current = report()
    fetchMock.mockImplementation(async (path: string, init?: RequestInit) => {
      if (path === '/documents/config') {
        return { maxBytes: 1000, allowedExtensions: ['pdf'], scanDisclaimer: 'not scanned' }
      }
      if (path === '/daily-reports/r1' && init?.method === 'PATCH') {
        const body = JSON.parse(String(init.body)) as { workDone: string; version: number }
        expect(body.workDone).toBe('Poured footings and columns')
        expect(body.version).toBe(1)
        Object.assign(current, { workDone: body.workDone, version: 2 })
        return { ...current }
      }
      if (path === '/daily-reports/r1/submit') {
        const body = JSON.parse(String(init?.body)) as { version: number }
        expect(body.version).toBe(2)
        Object.assign(current, {
          status: 'SUBMITTED',
          submittedAt: '2026-12-21T10:00:00Z',
          submittedByName: 'Sue',
          version: 3,
        })
        return { ...current }
      }
      return { ...current }
    })
    renderPage()
    const workDone = await screen.findByDisplayValue('Poured footings')
    await userEvent.clear(workDone)
    await userEvent.type(workDone, 'Poured footings and columns')
    await confirmSubmit()
    await waitFor(() => {
      expect(screen.getByText('Poured footings and columns')).toBeInTheDocument()
    })
    expect(screen.getByText(/Submitted by Sue/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save draft' })).not.toBeInTheDocument()
    const patch = fetchMock.mock.calls.find((call) => call[0] === '/daily-reports/r1' && call[1]?.method === 'PATCH')
    const submitCall = fetchMock.mock.calls.find((call) => call[0] === '/daily-reports/r1/submit')
    expect(patch).toBeTruthy()
    expect(submitCall).toBeTruthy()
    expect(JSON.parse(String(submitCall?.[1]?.body)).version).toBe(2)
  })

  it('does not submit when saving the draft fails', async () => {
    fetchMock.mockImplementation(async (path: string, init?: RequestInit) => {
      if (path === '/documents/config') {
        return { maxBytes: 1000, allowedExtensions: ['pdf'], scanDisclaimer: 'not scanned' }
      }
      if (path === '/daily-reports/r1' && init?.method === 'PATCH') {
        throw new Error('This report was changed by someone else. Reload and try again.')
      }
      if (path === '/daily-reports/r1/submit') {
        throw new Error('submit should not be called')
      }
      return report()
    })
    renderPage()
    expect(await screen.findByRole('button', { name: 'Submit report' })).toBeInTheDocument()
    await confirmSubmit()
    expect(await screen.findByText('This report was changed by someone else. Reload and try again.')).toBeInTheDocument()
    expect(fetchMock.mock.calls.some((call) => call[0] === '/daily-reports/r1/submit')).toBe(false)
  })

  it('does not save or submit when the form is invalid', async () => {
    fetchMock.mockImplementation(async (path: string, init?: RequestInit) => {
      if (path === '/documents/config') {
        return { maxBytes: 1000, allowedExtensions: ['pdf'], scanDisclaimer: 'not scanned' }
      }
      if (init?.method === 'PATCH' || path.endsWith('/submit')) {
        throw new Error('mutation should not be called')
      }
      return report()
    })
    renderPage()
    const labour = await screen.findByDisplayValue('12')
    await userEvent.clear(labour)
    await userEvent.type(labour, '-1')
    await confirmSubmit()
    expect(await screen.findByText('Enter a whole number of 0 or more')).toBeInTheDocument()
    expect(fetchMock.mock.calls.some((call) => call[1]?.method === 'PATCH')).toBe(false)
    expect(fetchMock.mock.calls.some((call) => call[0] === '/daily-reports/r1/submit')).toBe(false)
  })
})
