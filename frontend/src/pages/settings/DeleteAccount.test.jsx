import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import DeleteAccount from './DeleteAccount.jsx'
import AccountDeleted from '../access/AccountDeleted.jsx'
import { deleteAccountRequest } from '../../features/auth/services/auth.service'

const logout = vi.fn()
let currentUser = { hasPassword: true }
let googleOptions
const requestCode = vi.fn()

vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: () => ({ currentUser, logout }) }))
vi.mock('../../features/auth/services/auth.service', () => ({ deleteAccountRequest: vi.fn() }))
vi.mock('@react-oauth/google', () => ({
  useGoogleLogin: (options) => { googleOptions = options; return requestCode },
}))

const fail = (status, extra = {}) => Object.assign(new Error('x'), { status, ...extra })

function Probe() {
  return <span>{useLocation().pathname}</span>
}

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/settings/delete-account']}>
      <Routes>
        <Route path="/settings/delete-account" element={<DeleteAccount />} />
        <Route path="/account-deleted" element={<><Probe /><AccountDeleted /></>} />
      </Routes>
    </MemoryRouter>,
  )
}

const start = () => fireEvent.click(screen.getByRole('button', { name: 'Eliminar mi cuenta' }))
const confirm = () => fireEvent.click(screen.getAllByRole('button', { name: 'Eliminar mi cuenta' }).at(-1))

describe('DeleteAccount', () => {
  beforeEach(() => {
    deleteAccountRequest.mockReset()
    logout.mockReset().mockResolvedValue()
    requestCode.mockReset()
    currentUser = { hasPassword: true }
  })

  it('says that what she posted in a community stays there (T38c)', () => {
    renderPage()
    expect(screen.getByText('Las publicaciones de tu perfil, tus comentarios y tus «me gusta».')).toBeInTheDocument()
    expect(screen.getByText('Lo que publicaste en una comunidad se queda en ella, firmado por la comunidad.')).toBeInTheDocument()
  })

  it('asks for the password before opening the confirmation', () => {
    renderPage()
    start()
    expect(screen.getByText('Escribe tu contraseña para confirmar')).toBeInTheDocument()
    expect(deleteAccountRequest).not.toHaveBeenCalled()
  })

  it('deletes with the password, shows the farewell with the date and closes the session', async () => {
    deleteAccountRequest.mockResolvedValue({ scheduledFor: '2026-11-15T10:00:00Z' })
    renderPage()
    fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: 'secret123' } })
    start()
    confirm()
    expect(await screen.findByText('Hasta pronto')).toBeInTheDocument()
    expect(screen.getByText(/15 de noviembre de 2026/)).toBeInTheDocument()
    expect(deleteAccountRequest).toHaveBeenCalledWith({ password: 'secret123' })
    await waitFor(() => expect(logout).toHaveBeenCalled())
  })

  it('shows 403, 409 and 429 inside the sheet without closing the session', async () => {
    renderPage()
    fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: 'secret123' } })
    start()
    deleteAccountRequest.mockRejectedValueOnce(fail(403))
    confirm()
    expect(await screen.findByText(/No hemos podido confirmar que seas tú/)).toBeInTheDocument()
    deleteAccountRequest.mockRejectedValueOnce(fail(409))
    confirm()
    expect(await screen.findByText(/única administradora/)).toBeInTheDocument()
    deleteAccountRequest.mockRejectedValueOnce(fail(429, { retryAfter: 1800 }))
    confirm()
    expect(await screen.findByText(/Inténtalo de nuevo en 30 min/)).toBeInTheDocument()
    expect(logout).not.toHaveBeenCalled()
  })

  it('Google-only accounts re-authenticate with Google and send the code', async () => {
    currentUser = { hasPassword: false }
    deleteAccountRequest.mockResolvedValue({ scheduledFor: '2026-11-15T10:00:00Z' })
    renderPage()
    expect(screen.queryByLabelText('Contraseña')).not.toBeInTheDocument()
    expect(googleOptions.prompt).toBe('login')
    expect(JSON.parse(googleOptions.claims).id_token.auth_time.essential).toBe(true)
    start()
    confirm()
    expect(requestCode).toHaveBeenCalled()
    googleOptions.onSuccess({ code: 'google-code' })
    expect(await screen.findByText('Hasta pronto')).toBeInTheDocument()
    expect(deleteAccountRequest).toHaveBeenCalledWith({ googleCode: 'google-code' })
  })
})
