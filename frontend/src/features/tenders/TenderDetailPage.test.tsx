import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { apiFetch } from '../../lib/api'
import { TenderDetailPage } from './TenderDetailPage'

afterEach(() => cleanup())

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'OWNER', membershipId: 'me' },
    hasPermission: () => true,
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetch: vi.fn(async (path: string) => {
    if (path === '/tenders/t1/history') {
      return [{
        id: 'h1',
        fromStatus: null,
        toStatus: 'DRAFT',
        reopen: false,
        reason: 'Tender registered',
        actorMembershipId: 'm1',
        actorName: 'Asha Rao',
        createdAt: '2026-01-01T00:00:00Z',
      }]
    }
    if (path === '/tenders/t1/requirements') {
      return [{
        id: 'r1',
        tenderId: 't1',
        title: 'Turnover certificate',
        description: null,
        category: 'FINANCIAL_TURNOVER',
        mandatory: true,
        status: 'IN_PROGRESS',
        notes: null,
        supportingDocumentId: null,
        supportingDocumentName: null,
        updatedAt: '2026-01-01T00:00:00Z',
        version: 0,
      }]
    }
    return {
      id: 't1',
      tenderReference: 'NIT-100',
      title: 'Depot electrical package',
      description: null,
      issuingOrganization: 'Northern Railway',
      department: null,
      location: 'Delhi',
      industry: 'RAILWAY',
      tenderType: 'OPEN',
      currency: 'INR',
      estimatedValue: '250000.50',
      emdAmount: '10000.00',
      tenderFee: null,
      publicationDate: '2026-01-01',
      documentDownloadDeadline: null,
      clarificationDeadline: null,
      submissionDeadline: '2026-02-01',
      openingDate: null,
      expectedCompletionPeriod: null,
      status: 'DRAFT',
      internalNotes: null,
      industryDetails: { zone: 'NR' },
      allowedTransitions: ['UNDER_REVIEW', 'CANCELLED'],
      reopenAllowed: false,
      editable: true,
      checklistEditable: true,
      createdByMembershipId: 'm1',
      createdByName: 'Asha Rao',
      updatedByMembershipId: 'm1',
      updatedByName: 'Asha Rao',
      createdAt: '2026-01-01T00:00:00Z',
      updatedAt: '2026-01-01T00:00:00Z',
      version: 1,
    }
  }),
  apiFetchPage: vi.fn(async () => ({ data: [], meta: null })),
  apiFetchBlob: vi.fn(),
  apiUpload: vi.fn(),
}))

vi.mock('../documents/DocumentPanel', () => ({
  DocumentPanel: () => <div>Tender documents</div>,
}))

describe('TenderDetailPage', () => {
  it('shows register details, status actions, and eligibility items', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <MemoryRouter initialEntries={['/app/tenders/t1']}>
            <Routes>
              <Route path="/app/tenders/:tenderId" element={<TenderDetailPage />} />
            </Routes>
          </MemoryRouter>
        </ToastProvider>
      </QueryClientProvider>,
    )
    expect(await screen.findByRole('heading', { name: 'Depot electrical package' })).toBeInTheDocument()
    expect(screen.getByDisplayValue('NIT-100')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Mark under review' })).toBeInTheDocument()
    expect(screen.getByText('Turnover certificate')).toBeInTheDocument()
    expect(screen.getByText(/Tender registered/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Mark under review' }))
    expect(screen.getByRole('button', { name: 'Update status' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Update status' }))
    await waitFor(() => {
      expect(apiFetch).toHaveBeenCalledWith('/tenders/t1/status', expect.objectContaining({ method: 'POST' }))
    })
    const statusCall = vi.mocked(apiFetch).mock.calls.find(([path]) => path === '/tenders/t1/status')
    const options = statusCall?.[1] as { body?: string }
    expect(JSON.parse(options.body ?? '{}')).toMatchObject({ status: 'UNDER_REVIEW', reopen: false, version: 1 })
  })

  it('requires a reason before opening the confirm dialog for terminal transitions', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <ToastProvider>
          <MemoryRouter initialEntries={['/app/tenders/t1']}>
            <Routes>
              <Route path="/app/tenders/:tenderId" element={<TenderDetailPage />} />
            </Routes>
          </MemoryRouter>
        </ToastProvider>
      </QueryClientProvider>,
    )
    expect(await screen.findByRole('heading', { name: 'Depot electrical package' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Mark cancelled' }))
    expect(await screen.findByText(/Add a reason for this status change/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Update status' })).not.toBeInTheDocument()
  })
})
