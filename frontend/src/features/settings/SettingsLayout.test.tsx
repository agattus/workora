import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { SettingsLayout } from './SettingsLayout'

vi.mock('../../lib/auth', () => ({
  useAuth: () => ({
    hasPermission: (permission: string) => permission === 'company:read' || permission === 'members:read',
  }),
}))

describe('SettingsLayout', () => {
  it('hides audit navigation without audit permission', () => {
    render(
      <MemoryRouter>
        <SettingsLayout />
      </MemoryRouter>,
    )
    expect(screen.getByText('Company')).toBeInTheDocument()
    expect(screen.getByText('People')).toBeInTheDocument()
    expect(screen.queryByText('Audit log')).not.toBeInTheDocument()
  })
})
