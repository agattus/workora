import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, cleanup } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/Toast'
import { WorkerDetailPage } from './WorkerDetailPage'

afterEach(() => cleanup())

const { auth } = vi.hoisted(() => ({ auth: { write: true } }))

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    user: { role: 'OWNER', membershipId: 'm1' },
    hasPermission: (permission: string) => {
      if (permission === 'workforce:write') return auth.write
      return permission === 'workforce:read' || permission === 'members:read'
    },
  }),
}))

vi.mock('../../lib/api', () => ({
  ApiClientError: class ApiClientError extends Error {},
  apiFetch: vi.fn(async () => ({
    id: 'w1',
    workerCode: 'W-100',
    fullName: 'Ravi Kumar',
    phone: '9990001111',
    email: 'ravi@example.com',
    designation: 'Jointer',
    employmentType: 'CONTRACTOR',
    status: 'ACTIVE',
    joiningDate: '2026-01-15',
    membershipId: 'm2',
    membershipName: 'Eli',
    membershipEmail: 'eli@example.com',
    notes: 'Night gang',
    updatedAt: '2026-01-01T00:00:00Z',
    version: 1,
  })),
  apiFetchPage: vi.fn(async () => ({
    data: [{ membershipId: 'm2', fullName: 'Eli', email: 'eli@example.com' }],
    meta: null,
  })),
}))

function renderDetail() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <MemoryRouter initialEntries={['/w1']}>
          <Routes>
            <Route path="/:workerId" element={<WorkerDetailPage />} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

describe('WorkerDetailPage', () => {
  it('lets writers edit, deactivate, and unlink a login', async () => {
    auth.write = true
    renderDetail()
    expect(await screen.findByRole('heading', { name: 'Ravi Kumar' })).toBeInTheDocument()
    expect(screen.getByText(/Linked login: Eli · eli@example.com/)).toBeInTheDocument()
    expect(screen.queryByText('m2')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Edit worker' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Deactivate worker' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Unlink login' })).toBeInTheDocument()
  })

  it('hides write actions when the user can only read', async () => {
    auth.write = false
    renderDetail()
    expect(await screen.findByRole('heading', { name: 'Ravi Kumar' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Edit worker' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Deactivate worker' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Unlink login' })).not.toBeInTheDocument()
  })
})
