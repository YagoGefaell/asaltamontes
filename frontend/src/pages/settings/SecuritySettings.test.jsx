import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import SecuritySettings from './SecuritySettings.jsx'
import { logoutEverywhereRequest } from '../../features/auth/services/auth.service'

const logout = vi.fn()
const navigate = vi.fn()

let currentUser = { hasPassword: true }
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ logout, currentUser }) }))
vi.mock('../../features/auth/services/auth.service', () => ({ logoutEverywhereRequest: vi.fn() }))
vi.mock('react-router-dom', async (importOriginal) => ({
  ...(await importOriginal()),
  useNavigate: () => navigate,
}))

describe('SecuritySettings', () => {
  beforeEach(() => {
    logout.mockReset()
    navigate.mockReset()
    logoutEverywhereRequest.mockReset()
  })

  it('revokes every session, logs out and goes to the access page at once, without asking', async () => {
    logoutEverywhereRequest.mockResolvedValue()
    logout.mockResolvedValue()

    render(<MemoryRouter><SecuritySettings /></MemoryRouter>)
    fireEvent.click(screen.getByText('Cerrar sesión en todos los dispositivos'))

    expect(screen.queryByRole('dialog')).toBeNull()
    await waitFor(() => expect(navigate).toHaveBeenCalledWith('/access'))
    expect(logoutEverywhereRequest).toHaveBeenCalledTimes(1)
    expect(logout).toHaveBeenCalledTimes(1)
  })

  it('shows the error in place when closing every session fails', async () => {
    logoutEverywhereRequest.mockRejectedValue(new Error('No se pudo'))
    render(<MemoryRouter><SecuritySettings /></MemoryRouter>)
    fireEvent.click(screen.getByText('Cerrar sesión en todos los dispositivos'))

    expect(await screen.findByText('No se pudo')).toBeTruthy()
    expect(logout).not.toHaveBeenCalled()
  })

  it('uses real links for the screens and a button for the action', () => {
    render(<MemoryRouter><SecuritySettings /></MemoryRouter>)
    expect(screen.getByRole('link', { name: /Cambiar email/ })).toHaveAttribute('href', '/settings/email')
    expect(screen.getByRole('link', { name: /Cambiar contraseña/ })).toHaveAttribute('href', '/settings/password')
    expect(screen.getByRole('link', { name: /Descargar mis datos/ })).toHaveAttribute('href', '/settings/export')
    expect(screen.getByRole('link', { name: /Eliminar cuenta/ })).toHaveAttribute('href', '/settings/delete-account')
    const everywhere = screen.getByRole('button', { name: /Cerrar sesión en todos los dispositivos/ })
    everywhere.focus()
    expect(everywhere).toHaveFocus()
  })

  it('puts the chevron only on rows that open a screen, not on the direct action', () => {
    render(<MemoryRouter><SecuritySettings /></MemoryRouter>)
    for (const name of [/Cambiar email/, /Cambiar contraseña/, /Descargar mis datos/, /Eliminar cuenta/]) {
      expect(screen.getByRole('link', { name }).textContent).toContain('›')
    }
    const everywhere = screen.getByRole('button', { name: /Cerrar sesión en todos los dispositivos/ })
    expect(everywhere.textContent).not.toContain('›')
    expect(screen.getByText(/Cierra tu sesión en el móvil/)).toBeInTheDocument()
  })

  it('offers «Cambiar contraseña» with a password and «Crear contraseña» without one (T24g)', () => {
    currentUser = { hasPassword: true }
    const { unmount } = render(<MemoryRouter><SecuritySettings /></MemoryRouter>)
    expect(screen.getByRole('link', { name: /Cambiar contraseña/ })).toHaveAttribute('href', '/settings/password')
    unmount()

    currentUser = { hasPassword: false }
    render(<MemoryRouter><SecuritySettings /></MemoryRouter>)
    expect(screen.getByRole('link', { name: /Crear contraseña/ })).toHaveAttribute('href', '/settings/password/create')
    expect(screen.queryByRole('link', { name: /Cambiar contraseña/ })).toBeNull()
  })
})
