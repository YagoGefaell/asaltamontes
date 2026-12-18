import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Access from './Access.jsx'
import Login from './Login.jsx'
import Register from './Register.jsx'
import { TERMS_VERSION } from '../../features/legal/legalDocuments.js'
import { getRegistrationModeRequest } from '../../features/auth/services/auth.service.js'

// BUG-112: the first Google login of a new email creates nothing; she fills the registration form (pre-filled)

const loginWithGoogle = vi.fn()
const completeGoogleSignup = vi.fn()

vi.mock('../../features/auth/hooks/useAuth.js', () => ({
  useAuth: () => ({ login: vi.fn(), register: vi.fn(), loginWithGoogle, completeGoogleSignup }),
}))
vi.mock('../../features/auth/services/auth.service.js', () => ({
  getRegistrationModeRequest: vi.fn(),
  isInviteError: (e) => e?.code === 'INVITE_INVALID',
  isTermsError: (e) => e?.code === 'TERMS_REQUIRED',
  isGoogleSignupExpired: (e) => e?.code === 'GOOGLE_SIGNUP_INVALID',
}))
vi.mock('../../shared/components/googleLogin.js', () => ({ isGoogleLoginEnabled: () => true }))
vi.mock('../../shared/components/GoogleLoginButton.jsx', () => ({
  GoogleLoginButton: ({ onLoginSuccess, onError }) => (
    <button type="button" onClick={async () => {
      try { await onLoginSuccess('oauth-code') } catch (e) { onError?.(e) }
    }}>Continuar con Google</button>
  ),
}))
vi.mock('../../features/legal/CookieNotice.jsx', () => ({ default: () => null }))

const PENDING = {
  signupRequired: true,
  signupToken: 'signed.signup.token',
  email: 'gema@gmail.com',
  fullName: 'Gema Google',
  suggestedUsername: 'gema',
}

const apiError = (code, extra = {}) => Object.assign(new Error('x'), { status: 400, code, ...extra })

function Where() {
  const location = useLocation()
  return <p data-testid="where">{location.pathname + location.search}</p>
}

const open = (start) => render(
  <MemoryRouter initialEntries={[start]}>
    <Routes>
      <Route path="/" element={<Access />} />
      <Route path="/login" element={<Login />} />
      <Route path="/register" element={<Register />} />
      <Route path="/home" element={<h1>Inicio</h1>} />
      <Route path="/events/:id" element={<h1>Quedada</h1>} />
    </Routes>
    <Where />
  </MemoryRouter>,
)

const type = (label, value) => fireEvent.change(screen.getByLabelText(label), { target: { value } })
const tick = () => fireEvent.click(screen.getByRole('checkbox'))
const submit = () => fireEvent.click(screen.getByRole('button', { name: 'Crear cuenta' }))

async function arriveFromGoogle(path = '/', mode = 'INVITE_ONLY') {
  getRegistrationModeRequest.mockResolvedValue(mode)
  loginWithGoogle.mockResolvedValue(PENDING)
  open(path)
  fireEvent.click(screen.getByText('Continuar con Google'))
  await screen.findByRole('heading', { name: 'Termina tu registro' })
  if (mode === 'INVITE_ONLY') await screen.findByLabelText('Código de invitación')
}

describe('Google sign-up from Access and Login (BUG-112)', () => {
  beforeEach(() => {
    loginWithGoogle.mockReset()
    completeGoogleSignup.mockReset()
    getRegistrationModeRequest.mockReset()
    localStorage.clear()
  })

  it.each(['/', '/login'])('from %s an existing account gets in: nothing else happens', async (path) => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    loginWithGoogle.mockResolvedValue(null)
    open(path)
    fireEvent.click(screen.getByText('Continuar con Google'))

    await waitFor(() => expect(loginWithGoogle).toHaveBeenCalledWith('oauth-code'))
    expect(screen.getByTestId('where')).toHaveTextContent(new RegExp(`^${path}$`))
    expect(completeGoogleSignup).not.toHaveBeenCalled()
  })

  it.each(['/', '/login'])('from %s a new email lands on the registration form filled in from Google', async (path) => {
    await arriveFromGoogle(path, 'INVITE_ONLY')

    expect(screen.getByTestId('where')).toHaveTextContent(/^\/register$/) // nothing sensitive in the address
    expect(screen.getByLabelText('Nombre completo')).toHaveValue('Gema Google')
    expect(screen.getByLabelText('Nombre de usuaria')).toHaveValue('gema')
    // The email comes verified from Google: it is not shown, there is nothing to edit
    expect(screen.queryByLabelText('Email')).not.toBeInTheDocument()
    expect(screen.getByLabelText('Código de invitación')).toHaveValue('')
    expect(screen.getByRole('checkbox')).not.toBeChecked()
    // the same form, but without the Google button and without passwords
    expect(screen.queryByText('Continuar con Google')).toBeNull()
    expect(document.querySelectorAll('input[type=password]')).toHaveLength(0)
    expect(JSON.stringify({ ...localStorage })).not.toContain(PENDING.signupToken)
  })

  it('in OPEN mode there is no invitation field, but the terms are still needed', async () => {
    await arriveFromGoogle('/', 'OPEN')
    await waitFor(() => expect(getRegistrationModeRequest).toHaveBeenCalled())
    expect(screen.queryByLabelText('Código de invitación')).toBeNull()

    submit()
    expect(await screen.findByText(/tienes que aceptar los términos/)).toBeInTheDocument()
    expect(completeGoogleSignup).not.toHaveBeenCalled()
  })

  it('sends nothing without the invitation (INVITE_ONLY) or without the terms, and says why', async () => {
    await arriveFromGoogle('/', 'INVITE_ONLY')
    submit()

    expect(await screen.findByText(/Escribe tu código de invitación/)).toBeInTheDocument()
    expect(screen.getByText(/tienes que aceptar los términos/)).toBeInTheDocument()
    expect(completeGoogleSignup).not.toHaveBeenCalled()
  })

  it('creates the account with the token, her edits, the invitation and the terms, and enters the app', async () => {
    completeGoogleSignup.mockResolvedValue()
    await arriveFromGoogle('/', 'INVITE_ONLY')
    type('Nombre de usuaria', ' Gema_Trail ')
    type('Código de invitación', ' k7mq 2xw9th ')
    tick()
    submit()

    await waitFor(() => expect(completeGoogleSignup).toHaveBeenCalledWith({
      signupToken: 'signed.signup.token',
      fullName: 'Gema Google',
      username: 'gema_trail',
      inviteCode: 'k7mq2xw9th',
      acceptedTermsVersion: TERMS_VERSION,
    }))
    expect(await screen.findByRole('heading', { name: 'Inicio' })).toBeInTheDocument()
  })

  it('validates the name and the username before sending', async () => {
    await arriveFromGoogle('/', 'OPEN')
    type('Nombre completo', '1234')
    type('Nombre de usuaria', 'a')
    tick()
    submit()

    expect(await screen.findByText('Solo letras, espacios, guiones y apóstrofos')).toBeInTheDocument()
    expect(screen.getByText(/Debe tener entre 3 y 30 caracteres/)).toBeInTheDocument()
    expect(completeGoogleSignup).not.toHaveBeenCalled()
  })

  it('shows the neutral message when the invitation is refused', async () => {
    completeGoogleSignup.mockRejectedValue(apiError('INVITE_INVALID'))
    await arriveFromGoogle('/', 'INVITE_ONLY')
    type('Código de invitación', 'MALO')
    tick()
    submit()

    expect(await screen.findByText('Código no válido o caducado')).toBeInTheDocument()
  })

  it('shows the server message when the terms version is outdated', async () => {
    completeGoogleSignup.mockRejectedValue(apiError('TERMS_REQUIRED', { message: 'Los términos han cambiado' }))
    await arriveFromGoogle('/', 'OPEN')
    tick()
    submit()

    expect(await screen.findByText('Los términos han cambiado')).toBeInTheDocument()
  })

  it('points at the username when it is taken', async () => {
    completeGoogleSignup.mockRejectedValue(apiError('X', { status: 409, errors: { username: 'Username ya registrado' } }))
    await arriveFromGoogle('/', 'OPEN')
    tick()
    submit()

    expect(await screen.findByText('Username ya registrado')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Termina tu registro' })).toBeInTheDocument()
  })

  it('goes back to the normal registration, with a notice, when the sign-up token has expired', async () => {
    completeGoogleSignup.mockRejectedValue(apiError('GOOGLE_SIGNUP_INVALID'))
    await arriveFromGoogle('/', 'OPEN')
    tick()
    submit()

    expect(await screen.findByRole('heading', { name: 'Crear cuenta' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent(/La sesión con Google ha caducado/)
    expect(screen.getByText('Continuar con Google')).toBeInTheDocument()
  })

  it('says the email already has an account when the server answers 409 without fields', async () => {
    completeGoogleSignup.mockRejectedValue(apiError('X', { status: 409 }))
    await arriveFromGoogle('/', 'OPEN')
    tick()
    submit()

    expect(await screen.findByText(/Ya existe una cuenta con este email/)).toBeInTheDocument()
  })

  it('lets her drop the Google data and register with another email', async () => {
    await arriveFromGoogle('/', 'OPEN')
    fireEvent.click(screen.getByRole('button', { name: 'Prefiero registrarme con otro email' }))

    expect(await screen.findByRole('heading', { name: 'Crear cuenta' })).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toBeInTheDocument()
    expect(screen.queryByRole('status')).toBeNull()
  })

  it('keeps the invitation she had typed in the registration form when she uses Google from there', async () => {
    getRegistrationModeRequest.mockResolvedValue('INVITE_ONLY')
    loginWithGoogle.mockResolvedValue(PENDING)
    open('/register')
    await screen.findByLabelText('Código de invitación')
    type('Código de invitación', 'K7MQ2XW9TH')
    fireEvent.click(screen.getByText('Continuar con Google'))

    await screen.findByRole('heading', { name: 'Termina tu registro' })
    expect(screen.getByLabelText('Código de invitación')).toHaveValue('K7MQ2XW9TH')
  })

  it('opening the invitation link and choosing Google keeps the code until the account is created (T98)', async () => {
    completeGoogleSignup.mockResolvedValue()
    await arriveFromGoogle('/register?invite=K7MQ2XW9TH')

    expect(screen.getByLabelText('Código de invitación')).toHaveValue('K7MQ2XW9TH')
    tick()
    submit()
    await waitFor(() => expect(completeGoogleSignup).toHaveBeenCalledWith(
      expect.objectContaining({ inviteCode: 'K7MQ2XW9TH' })))
    expect(localStorage.length).toBe(0)
  })

  it('keeps the code from the link when the Google token expires (T98)', async () => {
    completeGoogleSignup.mockRejectedValue(apiError('GOOGLE_SIGNUP_INVALID'))
    await arriveFromGoogle('/register?invite=K7MQ2XW9TH')
    tick()
    submit()

    expect(await screen.findByRole('heading', { name: 'Crear cuenta' })).toBeInTheDocument()
    expect(screen.getByLabelText('Código de invitación')).toHaveValue('K7MQ2XW9TH')
    expect(screen.getByTestId('where')).toHaveTextContent(/^\/register$/)
  })

  it('keeps the code from the link when she registers with another email (T98)', async () => {
    await arriveFromGoogle('/register?invite=K7MQ2XW9TH')
    fireEvent.click(screen.getByRole('button', { name: 'Prefiero registrarme con otro email' }))

    expect(await screen.findByRole('heading', { name: 'Crear cuenta' })).toBeInTheDocument()
    expect(screen.getByLabelText('Código de invitación')).toHaveValue('K7MQ2XW9TH')
  })

  it('a direct visit to /register (no state, as after opening the link) is the normal registration', async () => {
    getRegistrationModeRequest.mockResolvedValue('OPEN')
    open('/register')

    expect(await screen.findByRole('heading', { name: 'Crear cuenta' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Termina tu registro' })).toBeNull()
  })

  it('coming from the public page of an event, the new account lands on that event (T60b)', async () => {
    const from = '/events/01a18240-696f-77af-af2f-ba9d6b6e5e6b'
    completeGoogleSignup.mockResolvedValue()
    await arriveFromGoogle({ pathname: '/login', state: { from } }, 'OPEN')
    tick()
    submit()

    expect(await screen.findByRole('heading', { name: 'Quedada' })).toBeInTheDocument()
    expect(screen.getByTestId('where')).toHaveTextContent(from)
  })
})
