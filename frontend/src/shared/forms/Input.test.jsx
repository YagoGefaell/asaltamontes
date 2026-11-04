import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import Input from './Input.jsx'

describe('Input label association', () => {
  it('associates the label with the field even without an id', () => {
    render(<Input label="Nombre" value="" onChange={() => {}} />)
    const field = screen.getByLabelText('Nombre')
    fireEvent.click(screen.getByText('Nombre'))
    expect(field.tagName).toBe('INPUT')
  })

  it('keeps the id passed by the caller', () => {
    render(<Input label="Nombre" id="mi-id" value="" onChange={() => {}} />)
    expect(screen.getByLabelText('Nombre')).toHaveAttribute('id', 'mi-id')
  })

  it('works for textarea and select, and gives distinct ids to repeated inputs', () => {
    render(
      <>
        <Input label="Uno" as="textarea" value="" onChange={() => {}} />
        <Input label="Dos" as="select" value="" onChange={() => {}}><option value="">-</option></Input>
        <Input label="Tres" value="" onChange={() => {}} />
        <Input label="Cuatro" value="" onChange={() => {}} />
      </>,
    )
    const ids = ['Uno', 'Dos', 'Tres', 'Cuatro'].map((l) => screen.getByLabelText(l).id)
    expect(new Set(ids).size).toBe(4)
  })

  it('links the field to its error message', () => {
    render(<Input label="Nombre" error="Obligatorio" value="" onChange={() => {}} />)
    const field = screen.getByLabelText('Nombre')
    expect(field).toHaveAccessibleDescription('Obligatorio')
  })
})
