import { describe, it, expect, afterEach, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import { GoogleLoginButton } from './GoogleLoginButton.jsx'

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
