import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import DeleteAccountGoogleReturn from './DeleteAccountGoogleReturn.jsx'
import { deleteAccountRequest } from '../../features/auth/services/auth.service'
import { REAUTH_CREATE_PASSWORD, rememberReauthState } from '../../features/auth/utils/googleReauth.js'

const logout = vi.fn()
vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: () => ({ logout }) }))
vi.mock('../../features/auth/services/auth.service', () => ({ deleteAccountRequest: vi.fn() }))

function CodeShown() {
  const { state } = useLocation()
  return <span>crear con {state?.googleCode}</span>
}

const fail = (status) => Object.assign(new Error('x'), { status })

function renderReturn(query) {
  return render(
    <MemoryRouter initialEntries={[`/settings/delete-account/google-return${query}`]}>
      <Routes>
        <Route path="/settings/delete-account/google-return" element={<DeleteAccountGoogleReturn />} />
        <Route path="/account-deleted" element={<span>Hasta pronto</span>} />
        <Route path="/settings/delete-account" element={<span>formulario</span>} />
        <Route path="/settings/password/create" element={<CodeShown />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('DeleteAccountGoogleReturn (T24e)', () => {
  beforeEach(() => {
    deleteAccountRequest.mockReset()
    logout.mockReset().mockResolvedValue()
    sessionStorage.clear()
  })

  it('sends the code when the state is the one this tab started, then says goodbye and closes the session', async () => {
    rememberReauthState('st-1')
    deleteAccountRequest.mockResolvedValue({ scheduledFor: '2026-11-30T10:00:00Z' })
    renderReturn('?code=abc&state=st-1')
    expect(await screen.findByText('Hasta pronto')).toBeInTheDocument()
    expect(deleteAccountRequest).toHaveBeenCalledWith({ googleCode: 'abc' })
    await waitFor(() => expect(logout).toHaveBeenCalled())
    expect(sessionStorage.getItem('google-reauth-state')).toBeNull()
  })

  it('refuses a different or missing state without sending anything (CSRF)', async () => {
    rememberReauthState('st-1')
    renderReturn('?code=abc&state=other')
    expect(await screen.findByRole('alert')).toHaveTextContent(/No hemos podido confirmar/)
    expect(deleteAccountRequest).not.toHaveBeenCalled()
  })

  it('refuses a return that this tab never started, and a Google error', async () => {
    renderReturn('?code=abc&state=st-1')
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(deleteAccountRequest).not.toHaveBeenCalled()
  })

  it('shows the refusal of the backend and offers to go back', async () => {
    rememberReauthState('st-1')
    deleteAccountRequest.mockRejectedValue(fail(403))
    renderReturn('?code=abc&state=st-1')
    expect(await screen.findByRole('alert')).toHaveTextContent(/No hemos podido confirmar/)
    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    expect(await screen.findByText('formulario')).toBeInTheDocument()
    expect(logout).not.toHaveBeenCalled()
  })

  it('the last administrator of the platform is told so, not sent to a community (BUG-201)', async () => {
    rememberReauthState('st-1')
    deleteAccountRequest.mockRejectedValue(fail(409))
    renderReturn('?code=abc&state=st-1')
    expect(await screen.findByRole('alert')).toHaveTextContent(/única administradora de la aplicación/)
    expect(logout).not.toHaveBeenCalled()
  })

  it('a return started to create a password goes there with the code, and never deletes (T24g)', async () => {
    rememberReauthState('st-2', REAUTH_CREATE_PASSWORD)
    renderReturn('?code=xyz&state=st-2')
    expect(await screen.findByText('crear con xyz')).toBeInTheDocument()
    expect(deleteAccountRequest).not.toHaveBeenCalled()
    expect(logout).not.toHaveBeenCalled()
  })

  it('an unknown purpose is refused', async () => {
    sessionStorage.setItem('google-reauth-state', JSON.stringify({ state: 'st-3', purpose: 'something-else', at: Date.now() }))
    renderReturn('?code=abc&state=st-3')
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(deleteAccountRequest).not.toHaveBeenCalled()
  })
})
