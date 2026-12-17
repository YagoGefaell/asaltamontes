import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import CreatePassword from './CreatePassword.jsx'
import { createPasswordRequest, startPasswordGoogleReauthRequest } from '../../features/auth/services/auth.service'
import { renewPushDevice } from '../../features/push/webPush.js'

let currentUser
const setCurrentUser = vi.fn()
vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: () => ({ currentUser, setCurrentUser }) }))
vi.mock('../../features/auth/services/auth.service', () => ({
  createPasswordRequest: vi.fn(),
  startPasswordGoogleReauthRequest: vi.fn(),
}))
vi.mock('../../features/push/webPush.js', () => ({ renewPushDevice: vi.fn(() => Promise.resolve(false)) }))

const fail = (status, extra = {}) => Object.assign(new Error('x'), { status, ...extra })

function renderPage(state) {
  return render(
    <MemoryRouter initialEntries={[{ pathname: '/settings/password/create', state }]}>
      <Routes>
        <Route path="/settings/password/create" element={<CreatePassword />} />
        <Route path="/settings/security" element={<span>seguridad</span>} />
        <Route path="/settings/password" element={<span>cambiar</span>} />
      </Routes>
    </MemoryRouter>,
  )
}

const type = (label, value) => fireEvent.change(screen.getByLabelText(label), { target: { value } })

describe('CreatePassword (T24g)', () => {
  beforeEach(() => {
    currentUser = { hasPassword: false }
    setCurrentUser.mockReset()
    createPasswordRequest.mockReset()
    startPasswordGoogleReauthRequest.mockReset()
    sessionStorage.clear()
  })

  it('first confirms with Google, remembering the purpose with the state', async () => {
    const assign = vi.fn()
    vi.spyOn(window, 'location', 'get').mockReturnValue({ ...window.location, assign })
    startPasswordGoogleReauthRequest.mockResolvedValue({ url: 'https://accounts.google.com/x', state: 'st-1' })
    renderPage()

    expect(screen.queryByLabelText('Contraseña')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Confirmar con Google' }))

    await waitFor(() => expect(assign).toHaveBeenCalledWith('https://accounts.google.com/x'))
    expect(JSON.parse(sessionStorage.getItem('google-reauth-state'))).toMatchObject({ state: 'st-1', purpose: 'create-password' })
  })

  it('with the code, creates the password and goes back to Seguridad', async () => {
    createPasswordRequest.mockResolvedValue()
    renderPage({ googleCode: 'code-1' })

    type('Contraseña', 'monte-y-rio-2026')
    type('Repite la contraseña', 'monte-y-rio-2026')
    fireEvent.click(screen.getByRole('button', { name: 'Crear contraseña' }))

    expect(await screen.findByText('seguridad')).toBeInTheDocument()
    expect(createPasswordRequest).toHaveBeenCalledWith({ password: 'monte-y-rio-2026', confirmPassword: 'monte-y-rio-2026', googleCode: 'code-1' })
    expect(setCurrentUser).toHaveBeenCalled()
    // The server dropped every push device (BUG-202): this one signs up again if it was subscribed
    expect(renewPushDevice).toHaveBeenCalled()
  })

  it('checks the password like the sign-up before sending', () => {
    renderPage({ googleCode: 'code-1' })

    type('Contraseña', 'monte-y-rio-2026')
    type('Repite la contraseña', 'otra-cosa')
    fireEvent.click(screen.getByRole('button', { name: 'Crear contraseña' }))

    expect(screen.getByText('Las contraseñas no coinciden')).toBeInTheDocument()
    expect(createPasswordRequest).not.toHaveBeenCalled()
  })

  it('a refused confirmation goes back to the Google step', async () => {
    createPasswordRequest.mockRejectedValue(fail(403))
    renderPage({ googleCode: 'old-code' })

    type('Contraseña', 'monte-y-rio-2026')
    type('Repite la contraseña', 'monte-y-rio-2026')
    fireEvent.click(screen.getByRole('button', { name: 'Crear contraseña' }))

    expect(await screen.findByText(/Vuelve a confirmar con Google/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Confirmar con Google' })).toBeInTheDocument()
  })

  it('an account that already has a password goes to «Cambiar contraseña»', () => {
    currentUser = { hasPassword: true }
    renderPage({ googleCode: 'code-1' })
    expect(screen.getByText('cambiar')).toBeInTheDocument()
  })
})
