import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const login = vi.fn()
vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: () => ({ login, loginWithGoogle: vi.fn() }) }))
vi.mock('../../shared/components/GoogleLoginButton.jsx', () => ({ GoogleLoginButton: () => null }))

import Login from './Login.jsx'

const FROM = '/events/01a18240-696f-77af-af2f-ba9d6b6e5e6b'

function Where() {
  const location = useLocation()
  return <p data-testid="where">{location.pathname} {location.state?.from ?? ''}</p>
}

function open(state) {
  return render(
    <MemoryRouter initialEntries={[{ pathname: '/login', state }]}>
      <Routes>
        <Route path="/login" element={<Login />} />
        <Route path="*" element={<Where />} />
      </Routes>
    </MemoryRouter>,
  )
}

function logIn() {
  fireEvent.change(screen.getByPlaceholderText('Ej.: lucia_corre'), { target: { value: 'ana_p' } })
  fireEvent.change(document.querySelector('input[type=password]'), { target: { value: 'Montana-2026' } })
  fireEvent.click(screen.getByRole('button', { name: 'Entrar' }))
}

describe('Login from the public page of an event (T60c)', () => {
  beforeEach(() => {
    login.mockReset().mockResolvedValue()
  })

  it('«Ya tengo cuenta»: after logging in she lands on the event', async () => {
    open({ from: FROM })
    logIn()
    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent(FROM))
  })

  it('without an event, Home', async () => {
    open(undefined)
    logIn()
    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent(/^\/home$/))
  })

  it('«Crear cuenta» carries the event on to the registration form', () => {
    open({ from: FROM })
    fireEvent.click(screen.getByRole('link', { name: 'Crear cuenta' }))
    expect(screen.getByTestId('where')).toHaveTextContent(`/register ${FROM}`)
  })
})

describe('Login without Google configured (T105)', () => {
  it('shows no orphan «o» separator and no dots in the empty password', () => {
    open(undefined)
    expect(screen.queryByText('o')).not.toBeInTheDocument()
    expect(document.querySelector('input[type=password]')).not.toHaveAttribute('placeholder')
  })
})
