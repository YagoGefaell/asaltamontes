import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import SettingsMenu from './SettingsMenu.jsx'

const logout = vi.fn()
const navigate = vi.fn()

const pwa = vi.hoisted(() => ({ needRefresh: false }))
vi.mock('../../hooks/usePwaUpdate', () => ({ usePwaUpdate: () => pwa }))
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ logout }) }))
vi.mock('react-router-dom', async (importOriginal) => ({
  ...(await importOriginal()),
  useNavigate: () => navigate,
}))

describe('SettingsMenu', () => {
  beforeEach(() => {
    logout.mockReset()
    navigate.mockReset()
    pwa.needRefresh = false
  })

  it('logs out at once, without a confirmation', async () => {
    logout.mockResolvedValue()
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    fireEvent.click(screen.getByText('Cerrar sesión'))

    expect(screen.queryByRole('dialog')).toBeNull()
    await waitFor(() => expect(navigate).toHaveBeenCalledWith('/access'))
  })

  it('has no logout-everywhere here: it lives in Seguridad', () => {
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    expect(screen.queryByText('Cerrar sesión en todos los dispositivos')).toBeNull()
    expect(screen.getByText('Cerrar sesión').closest('button')).toHaveClass('logout-button')
  })

  it('goes to its own screen from «Enviar feedback» and «Instalar app», no sheet', () => {
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    expect(screen.getByRole('link', { name: /Enviar feedback/ })).toHaveAttribute('href', '/settings/feedback')
    expect(screen.getByRole('link', { name: /Instalar app/ })).toHaveAttribute('href', '/settings/install')
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('has the app version in its own screen, and flags it in the menu when an update waits (BUG-106)', () => {
    const { unmount } = render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    expect(screen.getByRole('link', { name: /Versión de la app/ })).toHaveAttribute('href', '/settings/version')
    expect(screen.queryByText('Actualización disponible')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Buscar actualizaciones' })).toBeNull()
    unmount()

    pwa.needRefresh = true
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    expect(screen.getByText('Actualización disponible')).toBeInTheDocument()
  })

  it('renders navigating rows as real links and action rows as buttons, all reachable by keyboard', () => {
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    const expected = {
      Perfil: '/settings/profile', Notificaciones: '/settings/notifications', 'Ajustes de privacidad': '/settings/privacy',
      Seguridad: '/settings/security', 'Verificar email': '/settings/verify-email',
      'Enviar feedback': '/settings/feedback', 'Instalar app': '/settings/install', 'Versión de la app': '/settings/version',
    }
    for (const [label, href] of Object.entries(expected)) {
      const link = screen.getByRole('link', { name: new RegExp(label) })
      expect(link).toHaveAttribute('href', href)
      link.focus()
      expect(link).toHaveFocus()
    }
    for (const label of ['Cerrar sesión']) {
      const button = screen.getByRole('button', { name: new RegExp(label) })
      expect(button).toHaveAttribute('type', 'button')
      expect(button).not.toHaveAttribute('tabindex', '-1')
      button.focus()
      expect(button).toHaveFocus()
    }
    expect(document.querySelectorAll('li[onclick], li[role="button"]')).toHaveLength(0)
    for (const gone of ['Cursos', 'Score en LinkedIn', 'Duolingo for Schools', 'Escoge un plan', 'Centro de ayuda']) {
      expect(screen.queryByText(gone)).toBeNull()
    }
  })
})
