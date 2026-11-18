import { describe, it, expect } from 'vitest'
import { render } from '@testing-library/react'
import CountBadge from './CountBadge'

describe('CountBadge (T29aw)', () => {
  it('renders nothing at zero or without a count', () => {
    const { container, rerender } = render(<CountBadge count={0} />)
    expect(container).toBeEmptyDOMElement()
    rerender(<CountBadge count={undefined} variant="dot" />)
    expect(container).toBeEmptyDOMElement()
  })

  it('shows the number, hidden from assistive tech (the link carries the label)', () => {
    const { container } = render(<CountBadge count={3} />)
    const badge = container.querySelector('.count-badge--number')
    expect(badge).toHaveTextContent('3')
    expect(badge).toHaveAttribute('aria-hidden', 'true')
  })

  it('caps the number at 9+', () => {
    const { container } = render(<CountBadge count={25} />)
    expect(container.querySelector('.count-badge')).toHaveTextContent('9+')
  })

  it('shows a dot without any number', () => {
    const { container } = render(<CountBadge count={12} variant="dot" />)
    const dot = container.querySelector('.count-badge--dot')
    expect(dot).toBeTruthy()
    expect(dot).toBeEmptyDOMElement()
    expect(dot).toHaveAttribute('aria-hidden', 'true')
  })
})
