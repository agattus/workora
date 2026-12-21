import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { UnavailablePage } from './UnavailablePage'

describe('UnavailablePage', () => {
  it('shows a Coming Soon state for a later-phase module', () => {
    render(<UnavailablePage title="Projects" phase="Phase 1" />)
    expect(screen.getByText('Coming Soon')).toBeInTheDocument()
    expect(screen.getByText(/not available yet/i)).toBeInTheDocument()
    expect(screen.getByText(/not operational in the current Workora release/i)).toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })
})
