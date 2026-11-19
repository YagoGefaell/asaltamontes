import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ChangePassword from './ChangePassword.jsx'
import { forgotPasswordRequest } from '../../features/auth/services/auth.service'

let currentUser
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ currentUser }) }))
vi.mock('../../features/auth/services/auth.service', () => ({ forgotPasswordRequest: vi.fn() }))

const fail = (status, retryAfter) => Object.assign(new Error('x'), { status, retryAfter })

describe('ChangePassword', () => {
  beforeEach(() => {
    currentUser = { email: 'ana@example.com', hasPassword: true }
    forgotPasswordRequest.mockReset()
  })

  it('sends the reset link to the email of the account and says where it went', async () => {
    forgotPasswordRequest.mockResolvedValue()
    render(<ChangePassword />)
    expect(screen.getByText(/Te enviaremos a ana@example.com/)).toBeInTheDocument()
    fireEvent.click(screen.getByText('Enviar enlace'))
    expect(await screen.findByText(/Te hemos enviado un enlace a ana@example.com/)).toBeInTheDocument()
    expect(forgotPasswordRequest).toHaveBeenCalledWith('ana@example.com')
  })

  it('shows 429 in place with the minutes to wait', async () => {
    forgotPasswordRequest.mockRejectedValue(fail(429, 600))
    render(<ChangePassword />)
    fireEvent.click(screen.getByText('Enviar enlace'))
    expect(await screen.findByText(/Inténtalo de nuevo en 10 min/)).toBeInTheDocument()
  })

  it('shows a generic error in place on other failures', async () => {
    forgotPasswordRequest.mockRejectedValue(fail(500))
    render(<ChangePassword />)
    fireEvent.click(screen.getByText('Enviar enlace'))
    expect(await screen.findByText('No se ha podido enviar el enlace. Inténtalo de nuevo.')).toBeInTheDocument()
  })

  it('sends a Google-only account to create a password instead (T24g)', () => {
    currentUser = { email: 'ana@gmail.com', hasPassword: false }
    render(
      <MemoryRouter initialEntries={['/settings/password']}>
        <Routes>
          <Route path="/settings/password" element={<ChangePassword />} />
          <Route path="/settings/password/create" element={<span>crear</span>} />
        </Routes>
      </MemoryRouter>,
    )
    expect(screen.getByText('crear')).toBeInTheDocument()
    expect(forgotPasswordRequest).not.toHaveBeenCalled()
  })
})
