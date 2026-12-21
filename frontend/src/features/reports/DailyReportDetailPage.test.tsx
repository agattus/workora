import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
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
  apiFetch: vi.fn(async (path: string) => {
    if (path === '/documents/config') {
      return { maxBytes: 1000, allowedExtensions: ['pdf'], scanDisclaimer: 'not scanned' }
    }
    return {
      id: 'r1',
      siteId: 's1',
      siteCode: 'YA-1',
      siteName: 'Yard A',
      projectId: 'p1',
      projectNumber: 'P-1',
      projectName: 'Depot',
      reportDate: '2026-12-21',
      status: 'SUBMITTED',
      weather: 'Clear',
      workDone: 'Poured footings',
      plannedNextDay: 'Cure',
      issues: null,
      safetyNotes: 'PPE on',
      labourCount: 12,
      staffCount: 2,
      visitorCount: 0,
      submittedAt: '2026-12-21T10:00:00Z',
      submittedByName: 'Sue',
      reviewedAt: null,
      reviewedByName: null,
      reviewNote: null,
      lastReturnNote: null,
      returnHistory: [],
      createdByName: 'Sue',
      version: 1,
    }
  }),
  apiFetchPage: vi.fn(async () => ({ data: [], meta: null })),
  apiFetchBlob: vi.fn(),
  apiUpload: vi.fn(),
}))

describe('DailyReportDetailPage', () => {
  it('shows submitted diary and review actions without an edit form', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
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
    expect(await screen.findByText(/Yard A/)).toBeInTheDocument()
    expect(screen.getByText('Poured footings')).toBeInTheDocument()
    expect(screen.getByText(/Submitted by Sue/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Mark reviewed' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Return report' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save draft' })).not.toBeInTheDocument()
  })
})
