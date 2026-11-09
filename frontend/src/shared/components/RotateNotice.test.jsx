import { render, screen } from '@testing-library/react'
import { describe, it, expect } from 'vitest'
import RotateNotice from './RotateNotice.jsx'

describe('RotateNotice', () => {
  it('tells the user to rotate the phone (CSS shows it only in landscape on touch devices)', () => {
    render(<RotateNotice />)
    expect(screen.getByRole('alert')).toHaveTextContent('Gira el móvil')
  })
})
