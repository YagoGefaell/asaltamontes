import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import RowsSkeleton from './RowsSkeleton.jsx'

describe('RowsSkeleton (T70c)', () => {
  it('announces the load once and draws a row per item, with no «Cargando…» text', () => {
    const { container } = render(<RowsSkeleton count={3} label="Cargando la lista" />)
    expect(screen.getByRole('status', { name: 'Cargando la lista' })).toBeTruthy()
    expect(container.querySelectorAll('.rows-skeleton__row')).toHaveLength(3)
    expect(container.querySelectorAll('.skeleton--circle')).toHaveLength(3)
    expect(container.textContent).toBe('')
  })

  it('follows the shape of the row: no avatar, one line and a switch', () => {
    const { container } = render(<RowsSkeleton count={2} avatar={0} lines={1} action="toggle" />)
    expect(container.querySelectorAll('.skeleton--circle')).toHaveLength(0)
    expect(container.querySelectorAll('.rows-skeleton__lines .skeleton')).toHaveLength(2)
    expect(container.querySelectorAll('.rows-skeleton__pill')).toHaveLength(2)
  })

  it('draws two buttons under each row for requests', () => {
    const { container } = render(<RowsSkeleton count={2} action="below" />)
    expect(container.querySelectorAll('.rows-skeleton__buttons .rows-skeleton__pill')).toHaveLength(4)
  })
})
