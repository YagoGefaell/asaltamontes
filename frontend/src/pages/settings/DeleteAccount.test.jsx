import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import DeleteAccount from './DeleteAccount.jsx'
import AccountDeleted from '../access/AccountDeleted.jsx'
import { deleteAccountRequest, startGoogleReauthRequest } from '../../features/auth/services/auth.service'
import i18n from '../../i18n/index.js'

const logout = vi.fn()
let currentUser = { hasPassword: true }

vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: () => ({ currentUser, logout }) }))
vi.mock('../../features/auth/services/auth.service', () => ({ deleteAccountRequest: vi.fn(), startGoogleReauthRequest: vi.fn() }))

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
    startGoogleReauthRequest.mockReset()
    sessionStorage.clear()
    currentUser = { hasPassword: true }
  })

  it('speaks English when the interface is in English, also in the farewell (T131)', async () => {
    i18n.changeLanguage('en')
    deleteAccountRequest.mockResolvedValue({ scheduledFor: '2026-12-31T10:00:00Z' })
    renderPage()
    expect(screen.getByText('What gets deleted')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Delete my account' }))
    expect(screen.getByText('Enter your password to confirm')).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'secret123' } })
    fireEvent.click(screen.getByRole('button', { name: 'Delete my account' }))
    expect(screen.getByText('Delete your account?')).toBeInTheDocument()
    fireEvent.click(screen.getAllByRole('button', { name: 'Delete my account' }).at(-1))
    expect(await screen.findByRole('heading', { name: 'See you soon' })).toBeInTheDocument()
    expect(screen.getByText(/It will be deleted for good on 31 December 2026\./)).toBeInTheDocument()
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
    expect(await screen.findByText(/única administradora de la aplicación/)).toBeInTheDocument()
    deleteAccountRequest.mockRejectedValueOnce(fail(429, { retryAfter: 1800 }))
    confirm()
    expect(await screen.findByText(/Inténtalo de nuevo en 30 min/)).toBeInTheDocument()
    expect(logout).not.toHaveBeenCalled()
  })

  it('Google-only accounts ask the backend for the Google URL, keep the state and go there (T24e)', async () => {
    currentUser = { hasPassword: false }
    startGoogleReauthRequest.mockResolvedValue({ url: 'https://accounts.google.com/o/oauth2/v2/auth?x=1', state: 'st-1' })
    const assign = vi.fn()
    vi.stubGlobal('location', { ...window.location, assign })
    renderPage()
    expect(screen.queryByLabelText('Contraseña')).not.toBeInTheDocument()
    start()
    confirm()
    await waitFor(() => expect(assign).toHaveBeenCalledWith('https://accounts.google.com/o/oauth2/v2/auth?x=1'))
    expect(JSON.parse(sessionStorage.getItem('google-reauth-state')).state).toBe('st-1')
    expect(deleteAccountRequest).not.toHaveBeenCalled()
    vi.unstubAllGlobals()
  })

  it('tells her when Google cannot be opened', async () => {
    currentUser = { hasPassword: false }
    startGoogleReauthRequest.mockRejectedValue(fail(409))
    renderPage()
    start()
    confirm()
    expect(await screen.findByText(/No se ha podido abrir Google/)).toBeInTheDocument()
  })
})
