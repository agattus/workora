import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { ContractDateLine } from './ContractDateLine'

afterEach(cleanup)

describe('ContractDateLine', () => {
  it('renders the muted date line when all dates are present', () => {
    const { container } = render(
      <ContractDateLine
        awardDate="2026-01-15"
        commencementDate="2026-02-01"
        completionDate="2026-12-31"
      />,
    )
    const line = screen.getByText('Award 15 Jan 2026 · Starts 1 Feb 2026 · Ends 31 Dec 2026')
    expect(line).toHaveClass('text-sm', 'text-slate-600')
    expect(container.querySelectorAll('p')).toHaveLength(1)
  })

  it('renders only the dates that have values', () => {
    render(
      <ContractDateLine
        awardDate={null}
        commencementDate="2026-02-01"
        completionDate={null}
      />,
    )
    expect(screen.getByText(/^Starts 1 Feb 2026$/)).toBeInTheDocument()
    expect(screen.queryByText(/Award/)).not.toBeInTheDocument()
    expect(screen.queryByText(/Ends/)).not.toBeInTheDocument()
  })

  it('renders nothing for a draft contract with no dates', () => {
    const { container } = render(
      <ContractDateLine awardDate={null} commencementDate={null} completionDate={null} />,
    )
    expect(container).toBeEmptyDOMElement()
  })
})
