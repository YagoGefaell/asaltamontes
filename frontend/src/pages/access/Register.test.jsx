import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Register from './Register.jsx'
import { getRegistrationModeRequest } from '../../features/auth/services/auth.service.js'
import { TERMS_VERSION } from '../../features/legal/legalDocuments.js'

const register = vi.fn()
const loginWithGoogle = vi.fn()
let launchGoogle

vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: () => ({ register, loginWithGoogle }) }))
vi.mock('../../features/auth/services/auth.service.js', () => ({
  getRegistrationModeRequest: vi.fn(),
  isInviteError: (e) => e?.code === 'INVITE_INVALID' || e?.code === 'INVITE_REQUIRED',
  isTermsError: (e) => e?.code === 'TERMS_REQUIRED',
}))
// The real button opens Google; here "launching" resolves straight to an OAuth code
vi.mock('../../shared/components/GoogleLoginButton.jsx', () => ({
  GoogleLoginButton: ({ onLoginSuccess, onBeforeLogin, onError }) => (
    <button type="button" onClick={async () => {
      if (onBeforeLogin && onBeforeLogin() === false) return
      launchGoogle()
      try { await onLoginSuccess('oauth-code') } catch (e) { onError?.(e) }
    }}>Continuar con Google</button>
  ),
}))

const fail = (code) => Object.assign(new Error('x'), { status: code === 'INVITE_REQUIRED' ? 403 : 400, code })
const tick = () => fireEvent.click(screen.getByRole('checkbox'))
const type = (label, value) => fireEvent.change(screen.getByLabelText(label), { target: { value } })

function Where() {
  const location = useLocation()
  return <p data-testid="where">{location.pathname + location.search}</p>
}

const open = (url = '/register') => render(<MemoryRouter initialEntries={[url]}><Register /><Where /></MemoryRouter>)

function fillForm() {
  const change = (el, value) => fireEvent.change(el, { target: { value } })
  change(screen.getByPlaceholderText('Nombre Completo'), 'Ana Perez')
  change(screen.getByPlaceholderText('Usuario'), 'ana_p')
  change(screen.getByPlaceholderText('email@example.com'), 'ana@example.com')
  const [password, confirm] = document.querySelectorAll('input[type=password]')
  change(password, 'Montana-2026')
  change(confirm, 'Montana-2026')
}

describe('Register with invitations (T25b)', () => {
  beforeEach(() => {
    register.mockReset()
    loginWithGoogle.mockReset()
    getRegistrationModeRequest.mockReset()
    launchGoogle = vi.fn()
  })

  it('shows the code field only when the mode is INVITE_ONLY', async () => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    const { unmount } = open()
    expect(await screen.findByLabelText('Código de invitación')).toBeInTheDocument()
    unmount()

    getRegistrationModeRequest.mockResolvedValue('OPEN')
    open()
    await waitFor(() => expect(getRegistrationModeRequest).toHaveBeenCalledTimes(2))
    expect(screen.queryByLabelText('Código de invitación')).toBeNull()
  })

  it('fills the field from ?invite= and takes the code out of the address bar', async () => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    open('/register?invite=K7MQ2XW9TH')

    expect(await screen.findByLabelText('Código de invitación')).toHaveValue('K7MQ2XW9TH')
    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent(/^\/register$/))
  })

  it('sends the code with the registration', async () => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    register.mockResolvedValue()
    open()
    await screen.findByLabelText('Código de invitación')
    type('Código de invitación', ' k7mq 2xw9th ')
    fillForm()
    tick()
    fireEvent.click(screen.getByText('Crear Cuenta', { selector: 'button' }))

    await waitFor(() => expect(register).toHaveBeenCalledWith(
      'Ana Perez', 'ana_p', 'ana@example.com', 'Montana-2026', 'Montana-2026', 'k7mq2xw9th', TERMS_VERSION))
  })

  it('does not call the server without a code in INVITE_ONLY', async () => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    open()
    await screen.findByLabelText('Código de invitación')
    fillForm()
    fireEvent.click(screen.getByText('Crear Cuenta', { selector: 'button' }))

    expect(await screen.findByText(/Escribe tu código de invitación/)).toBeInTheDocument()
    expect(register).not.toHaveBeenCalled()
  })

  it('shows one neutral message whatever the reason the code was refused', async () => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    register.mockRejectedValue(fail('INVITE_INVALID'))
    open('/register?invite=XXXX')
    await screen.findByLabelText('Código de invitación')
    fillForm()
    tick()
    fireEvent.click(screen.getByText('Crear Cuenta', { selector: 'button' }))

    expect(await screen.findByText('Código no válido o caducado')).toBeInTheDocument()
  })

  it('asks for the code BEFORE opening Google, so the single-use OAuth code is not wasted', async () => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    open()
    await screen.findByLabelText('Código de invitación')
    fireEvent.click(screen.getByText('Continuar con Google'))

    expect(await screen.findByText(/Escribe tu código de invitación/)).toBeInTheDocument()
    expect(launchGoogle).not.toHaveBeenCalled()
    expect(loginWithGoogle).not.toHaveBeenCalled()
  })

  it('launches Google with the code and passes it to the login', async () => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    loginWithGoogle.mockResolvedValue()
    open('/register?invite=K7MQ2XW9TH')
    await screen.findByLabelText('Código de invitación')
    tick()
    fireEvent.click(screen.getByText('Continuar con Google'))

    await waitFor(() => expect(loginWithGoogle).toHaveBeenCalledWith('oauth-code', 'K7MQ2XW9TH', TERMS_VERSION))
    expect(launchGoogle).toHaveBeenCalled()
  })

  it('launches Google without a code when registration is OPEN', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    loginWithGoogle.mockResolvedValue()
    open()
    await waitFor(() => expect(getRegistrationModeRequest).toHaveBeenCalled())
    await screen.findByText('Continuar con Google')
    await waitFor(() => expect(screen.queryByLabelText('Código de invitación')).toBeNull())
    tick()
    fireEvent.click(screen.getByText('Continuar con Google'))

    await waitFor(() => expect(loginWithGoogle).toHaveBeenCalledWith('oauth-code', '', TERMS_VERSION))
  })

  it('shows the neutral message when Google answers INVITE_REQUIRED or INVITE_INVALID', async () => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    loginWithGoogle.mockRejectedValue(fail('INVITE_INVALID'))
    open('/register?invite=MALO')
    await screen.findByLabelText('Código de invitación')
    tick()
    fireEvent.click(screen.getByText('Continuar con Google'))

    expect(await screen.findByText('Código no válido o caducado')).toBeInTheDocument()
  })

  it('starts with the terms unticked and links the legal texts', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    open()
    await screen.findByText('Continuar con Google')
    expect(screen.getByRole('checkbox')).not.toBeChecked()
    expect(screen.getByRole('link', { name: 'términos de uso' })).toHaveAttribute('href', '/legal/terminos')
    expect(screen.getByRole('link', { name: 'política de privacidad' })).toHaveAttribute('href', '/legal/privacidad')
    expect(screen.getByRole('link', { name: 'normas de la comunidad' })).toHaveAttribute('href', '/legal/normas')
    // Privacy is informed, not accepted as a contract: the processing does not rest on consent
    expect(screen.getByRole('checkbox').closest('label')).toHaveTextContent(/y he leído la política de privacidad\.$/)
  })

  it('does not register without ticking the terms, and says why', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    open()
    await screen.findByText('Continuar con Google')
    fillForm()
    fireEvent.click(screen.getByText('Crear Cuenta', { selector: 'button' }))

    expect(await screen.findByText(/tienes que aceptar los términos/)).toBeInTheDocument()
    expect(register).not.toHaveBeenCalled()
  })

  it('does not open Google without ticking the terms', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    open()
    await screen.findByText('Continuar con Google')
    fireEvent.click(screen.getByText('Continuar con Google'))

    expect(await screen.findByText(/tienes que aceptar los términos/)).toBeInTheDocument()
    expect(launchGoogle).not.toHaveBeenCalled()
    expect(loginWithGoogle).not.toHaveBeenCalled()
  })

  it('shows the server message when the terms version is outdated', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    register.mockRejectedValue(Object.assign(new Error('Los términos han cambiado'), { status: 400, code: 'TERMS_REQUIRED' }))
    open()
    await screen.findByText('Continuar con Google')
    fillForm()
    tick()
    fireEvent.click(screen.getByText('Crear Cuenta', { selector: 'button' }))

    expect(await screen.findByText('Los términos han cambiado')).toBeInTheDocument()
  })
})
