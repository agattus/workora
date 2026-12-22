import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { apiFetch } from '../../lib/api'
import type { DocumentRecord } from '../../lib/types'
import { TenderChecklist } from './TenderChecklist'

afterEach(() => cleanup())

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetch: vi.fn(async (path: string) => {
    if (path === '/tenders/t1/requirements') {
      return [{
        id: 'r1',
        tenderId: 't1',
        title: 'Turnover certificate',
        description: 'Last three years',
        category: 'FINANCIAL_TURNOVER',
        mandatory: true,
        status: 'IN_PROGRESS',
        notes: null,
        supportingDocumentId: null,
        supportingDocumentName: null,
        updatedAt: '2026-01-01T00:00:00Z',
        version: 3,
      }]
    }
    return {}
  }),
}))

const documents = [{ id: 'doc1', originalFilename: 'turnover.pdf' }] as unknown as DocumentRecord[]

function renderChecklist() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <TenderChecklist tenderId="t1" canWrite documents={documents} />
      </ToastProvider>
    </QueryClientProvider>,
  )
}

describe('TenderChecklist', () => {
  it('attaches a supporting document to an existing requirement', async () => {
    renderChecklist()
    expect(await screen.findByText('Turnover certificate')).toBeInTheDocument()
    expect(screen.getByText('Last three years')).toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText('Supporting document for Turnover certificate'), 'doc1')

    await waitFor(() => {
      expect(apiFetch).toHaveBeenCalledWith(
        '/tenders/t1/requirements/r1',
        expect.objectContaining({ method: 'PATCH' }),
      )
    })
    const call = vi.mocked(apiFetch).mock.calls.find(([path]) => path === '/tenders/t1/requirements/r1')
    const options = call?.[1] as { body?: string }
    expect(JSON.parse(options.body ?? '{}')).toMatchObject({
      supportingDocumentId: 'doc1',
      status: 'IN_PROGRESS',
      version: 3,
    })
  })

  it('asks for confirmation before removing a requirement', async () => {
    renderChecklist()
    expect(await screen.findByText('Turnover certificate')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Remove' }))
    expect(await screen.findByText('Remove this requirement?')).toBeInTheDocument()
    const deleteCalls = () => vi.mocked(apiFetch).mock.calls
      .filter(([path, options]) => path === '/tenders/t1/requirements/r1'
        && (options as { method?: string } | undefined)?.method === 'DELETE')
    expect(deleteCalls()).toHaveLength(0)

    const removeButtons = screen.getAllByRole('button', { name: 'Remove' })
    await userEvent.click(removeButtons[removeButtons.length - 1])
    await waitFor(() => {
      expect(deleteCalls().length).toBeGreaterThan(0)
    })
  })
})
