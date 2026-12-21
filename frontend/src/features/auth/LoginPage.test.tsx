import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../../lib/auth'
import { LoginPage } from './LoginPage'

vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo) => {
  const url = String(input)
  if (url.includes('/auth/refresh')) {
    return new Response(JSON.stringify({ success: false, error: { code: 'UNAUTHORIZED', message: 'missing' } }), { status: 401 })
  }
  if (url.includes('/auth/bootstrap-status')) {
    return new Response(JSON.stringify({ success: true, data: { enabled: true, available: true }, error: null }), { status: 200 })
  }
  return new Response(JSON.stringify({ success: true, data: null, error: null }), { status: 200 })
}))

describe('LoginPage', () => {
  it('shows validation errors for an empty submit', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <AuthProvider>
          <MemoryRouter>
            <LoginPage />
          </MemoryRouter>
        </AuthProvider>
      </QueryClientProvider>,
    )
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByText('Enter a valid email')).toBeInTheDocument()
  })
})
