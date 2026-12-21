import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import type { ContractRecord } from '../../lib/types'
import { ContractsPage } from './ContractsPage'

function contract(overrides: Partial<ContractRecord>): ContractRecord {
  return {
    id: 'c1',
    projectId: 'p1',
    projectNumber: 'P-1',
    projectName: 'Depot',
    contractNumber: 'C-1',
    revisionNumber: 1,
    supersedesContractId: null,
    contractType: 'Item rate',
    currency: 'INR',
    originalValue: '100000.00',
    revisedValue: '100000.00',
    awardDate: null,
    commencementDate: null,
    completionDate: null,
    status: 'DRAFT',
    updatedAt: '2026-01-01T00:00:00Z',
    version: 1,
    ...overrides,
  }
}

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetchPage: vi.fn(async () => ({
    data: [
      contract({
        id: 'full',
        contractNumber: 'C-FULL',
        status: 'ACTIVE',
        awardDate: '2026-01-15',
        commencementDate: '2026-02-01',
        completionDate: '2026-12-31',
      }),
      contract({
        id: 'partial',
        contractNumber: 'C-PARTIAL',
        awardDate: '2026-01-15',
      }),
      contract({
        id: 'draft',
        contractNumber: 'C-DRAFT',
      }),
    ],
    meta: null,
  })),
}))

describe('ContractsPage', () => {
  it('shows dates on list cards and omits empty date labels', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <ContractsPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText('Award 15 Jan 2026 · Starts 1 Feb 2026 · Ends 31 Dec 2026')).toBeInTheDocument()
    expect(screen.getByText(/^Award 15 Jan 2026$/)).toBeInTheDocument()
    expect(screen.getByText('C-DRAFT · Rev 1').closest('div')).not.toHaveTextContent(/Award|Starts|Ends/)
  })
})
