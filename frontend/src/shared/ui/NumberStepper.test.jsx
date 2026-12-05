import { useState } from 'react'
import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import NumberStepper from './NumberStepper.jsx'

function Harness({ initial = '', ...props }) {
  const [value, setValue] = useState(initial)
  return <NumberStepper value={value} onChange={setValue} {...props} />
}

describe('NumberStepper', () => {
  it('+ starts at `start` and then adds the step; − takes it away', () => {
    render(<Harness label="Distancia" unit="km" min={1} start={5} />)
    const field = screen.getByLabelText('Distancia')
    expect(screen.getByRole('button', { name: 'Menos distancia' })).toBeDisabled()
    fireEvent.click(screen.getByRole('button', { name: 'Más distancia' }))
    expect(field).toHaveValue('5')
    fireEvent.click(screen.getByRole('button', { name: 'Más distancia' }))
    expect(field).toHaveValue('6')
    fireEvent.click(screen.getByRole('button', { name: 'Menos distancia' }))
    expect(field).toHaveValue('5')
    expect(screen.getByText('km')).toBeInTheDocument()
  })

  it('can be typed, decimals with a comma included, and keeps the decimals when stepping', () => {
    render(<Harness label="Distancia" min={1} inputMode="decimal" />)
    fireEvent.change(screen.getByLabelText('Distancia'), { target: { value: '7,5' } })
    fireEvent.click(screen.getByRole('button', { name: 'Más distancia' }))
    expect(screen.getByLabelText('Distancia')).toHaveValue('8.5')
  })

  it('with an empty label, − below the minimum empties it and the field says so', () => {
    render(<Harness label="Plazas" emptyLabel="Sin límite" min={1} start={10} initial="1" />)
    fireEvent.click(screen.getByRole('button', { name: 'Menos plazas' }))
    expect(screen.getByLabelText('Plazas')).toHaveValue('')
    expect(screen.getByPlaceholderText('Sin límite')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Más plazas' }))
    expect(screen.getByLabelText('Plazas')).toHaveValue('10')
  })

  it('does not go past the maximum and shows its error', () => {
    render(<Harness label="Plazas" max={500} initial="500" error="Como máximo 500 plazas" />)
    expect(screen.getByRole('button', { name: 'Más plazas' })).toBeDisabled()
    expect(screen.getByText('Como máximo 500 plazas')).toBeInTheDocument()
    expect(screen.getByLabelText('Plazas')).toHaveAttribute('aria-invalid', 'true')
  })
})
