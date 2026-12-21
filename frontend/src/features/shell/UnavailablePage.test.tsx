import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { UnavailablePage } from './UnavailablePage'

describe('UnavailablePage', () => {
  it('explains that a later-phase module is not available', () => {
    render(<UnavailablePage title="Projects" phase="Phase 1" />)
    expect(screen.getByText(/not available in this foundation release/i)).toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })
})
