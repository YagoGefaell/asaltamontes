import { describe, it, expect, afterEach, beforeEach, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { GoogleLoginButton } from './GoogleLoginButton.jsx'
import { TERMS_VERSION } from '../../features/legal/legalDocuments.js'

const startGoogle = vi.fn()
vi.mock('@react-oauth/google', () => ({ useGoogleLogin: () => startGoogle }))

describe('GoogleLoginButton without VITE_GOOGLE_CLIENT_ID (BUG-075)', () => {
  afterEach(() => vi.unstubAllEnvs())

  it('renders nothing instead of crashing, so the rest of the login page still shows', () => {
    vi.stubEnv('VITE_GOOGLE_CLIENT_ID', '')
    vi.spyOn(console, 'warn').mockImplementation(() => {})
    render(
      <div>
        <input aria-label="usuario" />
        <GoogleLoginButton onLoginSuccess={() => {}} />
      </div>,
    )
    expect(screen.getByLabelText('usuario')).toBeInTheDocument()
    expect(screen.queryByText('Continuar con Google')).not.toBeInTheDocument()
  })
})

describe('GoogleLoginButton askTerms (BUG-112)', () => {
  beforeEach(() => {
    vi.stubEnv('VITE_GOOGLE_CLIENT_ID', 'client-id')
    startGoogle.mockReset()
    localStorage.clear()
  })
  afterEach(() => vi.unstubAllEnvs())

  const renderButton = () => render(<MemoryRouter><GoogleLoginButton askTerms onLoginSuccess={() => {}} /></MemoryRouter>)

  it('asks for the terms before opening Google, and only opens it once they are ticked', () => {
    renderButton()
    fireEvent.click(screen.getByRole('button', { name: 'Continuar con Google' }))
    expect(startGoogle).not.toHaveBeenCalled()
    expect(screen.getByText('Antes de continuar')).toBeInTheDocument()

    const sheetButton = screen.getAllByRole('button', { name: 'Continuar con Google' }).at(-1)
    fireEvent.click(sheetButton)
    expect(screen.getByText(/Acepta los términos/)).toBeInTheDocument()
    expect(startGoogle).not.toHaveBeenCalled()

    fireEvent.click(screen.getByRole('checkbox'))
    fireEvent.click(sheetButton)
    expect(startGoogle).toHaveBeenCalledTimes(1)
    expect(JSON.parse(localStorage.getItem('asaltamontes.googleTermsAccepted'))).toBe(TERMS_VERSION)
  })

  it('does not ask again on a device that already accepted the current terms', () => {
    localStorage.setItem('asaltamontes.googleTermsAccepted', JSON.stringify(TERMS_VERSION))
    renderButton()
    fireEvent.click(screen.getByRole('button', { name: 'Continuar con Google' }))
    expect(startGoogle).toHaveBeenCalledTimes(1)
    expect(screen.queryByText('Antes de continuar')).not.toBeInTheDocument()
  })
})
