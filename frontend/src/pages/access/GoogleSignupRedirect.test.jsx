import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Access from './Access.jsx'
import Login from './Login.jsx'
import Register from './Register.jsx'
import { TERMS_VERSION } from '../../features/legal/legalDocuments.js'
import { getRegistrationModeRequest } from '../../features/auth/services/auth.service.js'

const loginWithGoogle = vi.fn()

vi.mock('../../features/auth/hooks/useAuth.js', () => ({
  useAuth: () => ({ login: vi.fn(), register: vi.fn(), loginWithGoogle }),
}))
vi.mock('../../features/auth/services/auth.service.js', () => ({
  getRegistrationModeRequest: vi.fn(),
  isInviteError: (e) => e?.code === 'INVITE_INVALID' || e?.code === 'INVITE_REQUIRED',
  isTermsError: (e) => e?.code === 'TERMS_REQUIRED',
}))
vi.mock('../../shared/components/GoogleLoginButton.jsx', () => ({
  GoogleLoginButton: ({ onLoginSuccess, onError }) => (
    <button type="button" onClick={async () => {
      try { await onLoginSuccess('oauth-code') } catch (e) { onError?.(e) }
    }}>Continuar con Google</button>
  ),
}))
vi.mock('../../features/legal/CookieNotice.jsx', () => ({ default: () => null }))

const fail = (code) => Object.assign(new Error('x'), { code })

const open = (start) => render(
  <MemoryRouter initialEntries={[start]}>
    <Routes>
      <Route path="/" element={<Access />} />
      <Route path="/login" element={<Login />} />
      <Route path="/register" element={<Register />} />
    </Routes>
  </MemoryRouter>,
)

describe('Google sign-up from Access/Login (BUG-112)', () => {
  beforeEach(() => {
    loginWithGoogle.mockReset()
    getRegistrationModeRequest.mockReset()
  })

  it.each([
    ['/', 'INVITE_ONLY', 'INVITE_REQUIRED', /código de invitación/i],
    ['/', 'OPEN', 'TERMS_REQUIRED', /acepta los términos/i],
    ['/login', 'INVITE_ONLY', 'INVITE_REQUIRED', /código de invitación/i],
    ['/login', 'OPEN', 'TERMS_REQUIRED', /acepta los términos/i],
  ])('from %s (%s) with %s she lands on /register with a notice', async (path, mode, code, text) => {
    getRegistrationModeRequest.mockResolvedValue(mode)
    loginWithGoogle.mockRejectedValue(fail(code))
    open(path)
    fireEvent.click(screen.getByText('Continuar con Google'))
    expect(await screen.findByRole('heading', { name: 'Crear Cuenta' })).toBeInTheDocument()
    const notice = await screen.findByRole('status')
    expect(notice).toHaveTextContent(/Aún no tienes cuenta/)
    expect(notice).toHaveTextContent(text)
    if (mode === 'OPEN') expect(notice).not.toHaveTextContent(/código/i)
    expect(screen.queryByRole('alert')).toBeNull()
  })

  it('focuses the invitation code field in INVITE_ONLY mode', async () => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    loginWithGoogle.mockRejectedValue(fail('INVITE_REQUIRED'))
    open('/')
    fireEvent.click(screen.getByText('Continuar con Google'))
    const input = await screen.findByLabelText('Código de invitación')
    await waitFor(() => expect(input).toHaveFocus())
  })

  it('shows no notice when /register is opened directly', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    open('/register')
    await screen.findByRole('heading', { name: 'Crear Cuenta' })
    expect(screen.queryByRole('status')).toBeNull()
  })

  it('keeps other Google errors on the same screen', async () => {
    loginWithGoogle.mockRejectedValue(Object.assign(new Error('Google falló'), { code: 'OTHER' }))
    open('/')
    fireEvent.click(screen.getByText('Continuar con Google'))
    expect(await screen.findByRole('alert')).toHaveTextContent('Google falló')
    expect(screen.queryByRole('heading', { name: 'Crear Cuenta' })).toBeNull()
  })

  it.each(['/', '/login'])('%s sends the accepted terms version with the Google code', async (start) => {
    loginWithGoogle.mockResolvedValue({})
    open(start)
    fireEvent.click(screen.getByRole('button', { name: 'Continuar con Google' }))
    await waitFor(() => expect(loginWithGoogle).toHaveBeenCalledWith('oauth-code', undefined, TERMS_VERSION))
  })
})
