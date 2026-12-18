import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import LoginForm from './LoginForm.jsx'
import RegisterForm from './RegisterForm.jsx'

describe('auth forms: fields are found by their label', () => {
  it('LoginForm', () => {
    render(<LoginForm onSubmit={() => {}} />)
    expect(screen.getByLabelText('Nombre de usuaria')).toBeInTheDocument()
    expect(screen.getByLabelText('Contraseña')).toBeInTheDocument()
  })

  it('RegisterForm', () => {
    render(<RegisterForm onSubmit={() => {}} />)
    for (const label of ['Nombre completo', 'Nombre de usuaria', 'Email', 'Contraseña', 'Confirmar contraseña']) {
      expect(screen.getByLabelText(label)).toBeInTheDocument()
    }
  })
})
