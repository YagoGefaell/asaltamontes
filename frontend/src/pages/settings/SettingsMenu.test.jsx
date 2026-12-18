import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import SettingsMenu from './SettingsMenu.jsx'
import * as admin from '../../features/admin/services/admin.service.js'

const logout = vi.fn()
const auth = vi.hoisted(() => ({ currentUser: { email: 'ana@example.com', isVerified: true } }))
const navigate = vi.fn()

const pwa = vi.hoisted(() => ({ needRefresh: false }))
vi.mock('../../hooks/usePwaUpdate', () => ({ usePwaUpdate: () => pwa }))
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ logout, currentUser: auth.currentUser }) }))
vi.mock('react-router-dom', async (importOriginal) => ({
  ...(await importOriginal()),
  useNavigate: () => navigate,
}))

vi.mock('../../features/admin/services/admin.service.js', () => ({
  getAdminReportsRequest: vi.fn(),
  getAdminInvitesRequest: vi.fn(),
}))

describe('SettingsMenu', () => {
  beforeEach(() => {
    logout.mockReset()
    navigate.mockReset()
    pwa.needRefresh = false
    auth.currentUser = { email: 'ana@example.com', isVerified: true }
    admin.getAdminReportsRequest.mockReset().mockRejectedValue(Object.assign(new Error('x'), { status: 403 }))
    admin.getAdminInvitesRequest.mockReset().mockRejectedValue(Object.assign(new Error('x'), { status: 403 }))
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
    // Direct action: text button, no chevron, with its line
    const logoutButton = screen.getByRole('button', { name: 'Cerrar sesión' })
    expect(logoutButton).toHaveClass('settings-action__button--danger')
    expect(logoutButton.textContent).not.toContain('›')
    expect(screen.getByText('Sales de este dispositivo.')).toBeInTheDocument()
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
      Perfil: '/settings/profile', Notificaciones: '/settings/notifications', Privacidad: '/settings/privacy',
      Seguridad: '/settings/security', 'Legal y normas': '/settings/legal',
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

  it('groups the legal texts in one «Legal y normas» row', () => {
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    expect(screen.getByRole('link', { name: /Legal y normas/ })).toHaveAttribute('href', '/settings/legal')
    for (const gone of ['Términos de uso', 'Normas de la comunidad', 'Legal']) {
      expect(screen.queryByText(gone)).toBeNull()
    }
    expect(screen.getAllByRole('heading').map((h) => h.textContent)).toEqual(['Cuenta', 'Aplicación'])
  })

  it('shows nothing about verification once the email is verified', () => {
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    expect(screen.queryByText(/Verific/)).toBeNull()
    expect(document.querySelector('a[href="/settings/verify-email"]')).toBeNull()
  })

  it('puts a notice at the top while the email is not verified', () => {
    auth.currentUser = { email: 'ana@example.com', isVerified: false }
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    const notice = screen.getByRole('link', { name: /Verifica tu email/ })
    expect(notice).toHaveAttribute('href', '/settings/verify-email')
    expect(notice).toHaveTextContent('ana@example.com')
    expect(document.querySelector('.settings-menu').firstElementChild).toBe(notice)
  })

  it('has no Moderación section for someone who is not staff', async () => {
    admin.getAdminReportsRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 403 }))
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    await waitFor(() => expect(admin.getAdminReportsRequest).toHaveBeenCalled())
    expect(screen.queryByText('Moderación')).toBeNull()
  })

  it('gives a moderator one row per section, each to its own screen, without the ADMIN ones', async () => {
    admin.getAdminReportsRequest.mockResolvedValue({ items: [] })
    admin.getAdminInvitesRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 403 }))
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    expect(await screen.findByRole('link', { name: /Denuncias/ })).toHaveAttribute('href', '/admin/reports')
    expect(screen.getByRole('link', { name: /^Feedback/ })).toHaveAttribute('href', '/admin/feedback')
    await waitFor(() => expect(admin.getAdminInvitesRequest).toHaveBeenCalled())
    expect(screen.queryByRole('link', { name: /Verificaciones/ })).toBeNull()
    expect(screen.queryByRole('link', { name: /Invitaciones/ })).toBeNull()
    expect(screen.queryByRole('link', { name: /Estado/ })).toBeNull()
    expect(screen.queryByRole('link', { name: /Usuarias/ })).toBeNull()
  })

  it('adds Verificaciones and Invitaciones for an ADMIN', async () => {
    admin.getAdminReportsRequest.mockResolvedValue({ items: [] })
    admin.getAdminInvitesRequest.mockResolvedValue({ items: [] })
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    expect(await screen.findByRole('link', { name: /Verificaciones/ })).toHaveAttribute('href', '/admin/verifications')
    expect(screen.getByRole('link', { name: /Invitaciones/ })).toHaveAttribute('href', '/admin/invites')
    expect(screen.getByRole('link', { name: /Estado/ })).toHaveAttribute('href', '/admin/status')
    expect(screen.getByRole('link', { name: /Métricas/ })).toHaveAttribute('href', '/admin/metrics')
    expect(screen.getByRole('link', { name: /Usuarias/ })).toHaveAttribute('href', '/admin/users')
  })
})
