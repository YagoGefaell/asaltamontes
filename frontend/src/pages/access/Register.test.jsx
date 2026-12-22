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
  isInviteError: (e) => e?.code === 'INVITE_INVALID',
  isTermsError: (e) => e?.code === 'TERMS_REQUIRED',
  isGoogleSignupExpired: (e) => e?.code === 'GOOGLE_SIGNUP_INVALID',
}))
// The real button opens Google; here "launching" resolves straight to an OAuth code
vi.mock('../../shared/components/googleLogin.js', () => ({ isGoogleLoginEnabled: () => true }))
vi.mock('../../shared/components/GoogleLoginButton.jsx', () => ({
  GoogleLoginButton: ({ onLoginSuccess, onError }) => (
    <button type="button" onClick={async () => {
      launchGoogle()
      try { await onLoginSuccess('oauth-code') } catch (e) { onError?.(e) }
    }}>Continuar con Google</button>
  ),
}))

const fail = (code) => Object.assign(new Error('x'), { status: 400, code })
const tick = () => fireEvent.click(screen.getByRole('checkbox'))
const type = (label, value) => fireEvent.change(screen.getByLabelText(label), { target: { value } })

function Where() {
  const location = useLocation()
  return <p data-testid="where">{location.pathname + location.search}</p>
}

const open = (url = '/register') => render(<MemoryRouter initialEntries={[url]}><Register /><Where /></MemoryRouter>)

function fillForm() {
  const change = (el, value) => fireEvent.change(el, { target: { value } })
  change(screen.getByLabelText('Nombre completo'), 'Ana Perez')
  change(screen.getByPlaceholderText('Ej.: lucia_corre'), 'ana_p')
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
    fireEvent.click(screen.getByText('Crear cuenta', { selector: 'button' }))

    await waitFor(() => expect(register).toHaveBeenCalledWith(
      'Ana Perez', 'ana_p', 'ana@example.com', 'Montana-2026', 'Montana-2026', 'k7mq2xw9th', TERMS_VERSION))
  })

  it('does not call the server without a code in INVITE_ONLY', async () => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    open()
    await screen.findByLabelText('Código de invitación')
    fillForm()
    fireEvent.click(screen.getByText('Crear cuenta', { selector: 'button' }))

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
    fireEvent.click(screen.getByText('Crear cuenta', { selector: 'button' }))

    expect(await screen.findByText('Código no válido o caducado')).toBeInTheDocument()
  })

  it('opens Google without asking for the code or the terms first: they are asked in the pre-filled form (BUG-112)', async () => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    loginWithGoogle.mockResolvedValue(null)
    open()
    await screen.findByLabelText('Código de invitación')
    fireEvent.click(screen.getByText('Continuar con Google'))

    await waitFor(() => expect(loginWithGoogle).toHaveBeenCalledWith('oauth-code'))
    expect(launchGoogle).toHaveBeenCalled()
    expect(screen.queryByText(/Escribe tu código de invitación/)).toBeNull()
    expect(screen.queryByText(/tienes que aceptar los términos/)).toBeNull()
  })

  it('shows the Google error in place', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    loginWithGoogle.mockRejectedValue(new Error('Error al redirigir a Google'))
    open()
    await screen.findByText('Continuar con Google')
    fireEvent.click(screen.getByText('Continuar con Google'))

    expect(await screen.findByText('Error al redirigir a Google')).toBeInTheDocument()
  })

  it('without router state it is the normal registration, with the Google button', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    open()
    expect(await screen.findByRole('heading', { name: 'Crear cuenta' })).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).not.toHaveAttribute('readonly')
    expect(screen.getByText('Continuar con Google')).toBeInTheDocument()
  })

  it('says the Google session expired when she comes back from a stale sign-up', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    render(
      <MemoryRouter initialEntries={[{ pathname: '/register', state: { googleExpired: true } }]}>
        <Register />
      </MemoryRouter>,
    )
    expect(await screen.findByRole('status')).toHaveTextContent(/La sesión con Google ha caducado/)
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
    fireEvent.click(screen.getByText('Crear cuenta', { selector: 'button' }))

    expect(await screen.findByText(/tienes que aceptar los términos/)).toBeInTheDocument()
    expect(register).not.toHaveBeenCalled()
  })

  it('shows the server message when the terms version is outdated', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    register.mockRejectedValue(Object.assign(new Error('Los términos han cambiado'), { status: 400, code: 'TERMS_REQUIRED' }))
    open()
    await screen.findByText('Continuar con Google')
    fillForm()
    tick()
    fireEvent.click(screen.getByText('Crear cuenta', { selector: 'button' }))

    expect(await screen.findByText('Los términos han cambiado')).toBeInTheDocument()
  })

  it('after signing up from the public page of an event she lands on that event (T60b)', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    register.mockResolvedValue()
    const from = '/events/01a18240-696f-77af-af2f-ba9d6b6e5e6b'
    render(<MemoryRouter initialEntries={[{ pathname: '/register', state: { from } }]}><Register /><Where /></MemoryRouter>)
    await waitFor(() => expect(getRegistrationModeRequest).toHaveBeenCalled())
    fillForm()
    tick()
    fireEvent.click(screen.getByText('Crear cuenta', { selector: 'button' }))

    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent(from))
  })

  it('«Iniciar sesión» carries the event on to the login page (T60c)', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    const from = '/events/01a18240-696f-77af-af2f-ba9d6b6e5e6b'
    function State() {
      return <p data-testid="state">{useLocation().state?.from ?? ''}</p>
    }
    render(<MemoryRouter initialEntries={[{ pathname: '/register', state: { from } }]}><Register /><Where /><State /></MemoryRouter>)
    await waitFor(() => expect(getRegistrationModeRequest).toHaveBeenCalled())
    fireEvent.click(screen.getByRole('link', { name: 'Iniciar sesión' }))

    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent(/^\/login$/))
    expect(screen.getByTestId('state')).toHaveTextContent(from)
  })

  it('a return address that is not an event of the app goes to Home (T60b)', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    register.mockResolvedValue()
    render(<MemoryRouter initialEntries={[{ pathname: '/register', state: { from: '//evil.example/x' } }]}><Register /><Where /></MemoryRouter>)
    await waitFor(() => expect(getRegistrationModeRequest).toHaveBeenCalled())
    fillForm()
    tick()
    fireEvent.click(screen.getByText('Crear cuenta', { selector: 'button' }))

    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent(/^\/home$/))
  })
})

describe('Register texts (T105)', () => {
  it('sentence case, empty password fields and the «o» only before the Google button', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    open()
    expect(await screen.findByRole('heading', { name: 'Crear cuenta' })).toBeInTheDocument()
    expect(screen.getByLabelText('Confirmar contraseña')).toBeInTheDocument()
    for (const input of document.querySelectorAll('input[type=password]')) {
      expect(input).not.toHaveAttribute('placeholder')
    }
    expect(screen.getByText('o')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Continuar con Google' })).toBeInTheDocument()
  })
})
