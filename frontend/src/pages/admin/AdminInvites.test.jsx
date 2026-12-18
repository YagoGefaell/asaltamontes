import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import AdminInvitesScreen from './AdminInvitesScreen.jsx'
import { AdminOnlyGuard } from '../../app/guards/AdminOnlyGuard.jsx'
import * as service from '../../features/admin/services/admin.service.js'

const session = vi.hoisted(() => ({ role: 'ADMIN' }))
vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: () => ({ currentUser: { username: 'yago', role: session.role } }) }))
vi.mock('../../features/admin/services/admin.service.js', () => ({
  getAdminReportsRequest: vi.fn(),
  getAdminInvitesRequest: vi.fn(),
  createInviteRequest: vi.fn(),
  revokeInviteRequest: vi.fn(),
}))

const invite = (over = {}) => ({
  id: 'i1',
  status: 'ACTIVE',
  maxUses: 10,
  usedCount: 2,
  expiresAt: '2026-12-01T10:00:00Z',
  revokedAt: null,
  note: 'Grupo de Madrid',
  createdAt: '2026-11-01T10:00:00Z',
  createdBy: 'yago',
  redeemedBy: [{ username: 'ana', redeemedAt: '2026-11-02T10:00:00Z' }],
  ...over,
})
const page = (items, nextBefore = null) => ({ items, hasMore: Boolean(nextBefore), nextBefore })

const open = () => render(
  <MemoryRouter initialEntries={['/admin/invites']}>
    <Routes>
      <Route element={<AdminOnlyGuard />}><Route path="/admin/invites" element={<AdminInvitesScreen />} /></Route>
      <Route path="/admin/reports" element={<p>denuncias</p>} />
    </Routes>
  </MemoryRouter>,
)

describe('Admin invitations screen (T25b, T29af)', () => {
  beforeEach(() => {
    session.role = 'ADMIN'
    vi.resetAllMocks()
    service.getAdminReportsRequest.mockResolvedValue({ items: [], hasMore: false, nextBefore: null })
  })

  it('sends a moderator typing /admin/invites to the reports', async () => {
    session.role = 'MODERATOR'
    open()

    expect(await screen.findByText('denuncias')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Invitaciones' })).toBeNull()
  })

  it('lists invitations with uses, expiry, who used them and status', async () => {
    service.getAdminInvitesRequest.mockResolvedValue(page([invite()]))
    open()

    expect(await screen.findByText('Grupo de Madrid')).toBeInTheDocument()
    expect(screen.getByText(/2 de 10 usos/)).toBeInTheDocument()
    expect(screen.getByText('Usada por @ana')).toBeInTheDocument()
    expect(screen.getByText('Activa')).toBeInTheDocument()
  })

  it('creates a code, shows it once and copies the link', async () => {
    const writeText = vi.fn().mockResolvedValue()
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true })
    service.getAdminInvitesRequest.mockResolvedValue(page([]))
    service.createInviteRequest.mockResolvedValue({ id: 'i9', code: 'K7MQ2XW9TH', maxUses: 5 })
    open()

    fireEvent.click(await screen.findByRole('button', { name: 'Crear invitación' }))
    fireEvent.change(screen.getByLabelText('Usos'), { target: { value: '5' } })
    fireEvent.change(screen.getByLabelText('Nota (opcional)'), { target: { value: 'Valencia' } })
    fireEvent.click(screen.getByRole('button', { name: 'Crear código' }))

    expect(await screen.findByTestId('invite-code')).toHaveTextContent('K7MQ2XW9TH')
    expect(service.createInviteRequest).toHaveBeenCalledWith({ maxUses: 5, expiresInDays: 30, note: 'Valencia' })
    fireEvent.click(screen.getByRole('button', { name: 'Copiar enlace' }))
    await waitFor(() => expect(writeText).toHaveBeenCalledWith(`${window.location.origin}/register?invite=K7MQ2XW9TH`))
    await waitFor(() => expect(screen.getByTestId('invite-code')).toHaveTextContent('Enlace copiado'))
    await waitFor(() => expect(screen.getByTestId('invite-code')).toHaveTextContent('K7MQ2XW9TH'), { timeout: 4000 })
    expect(screen.getByRole('button', { name: 'Hecho' })).toBeInTheDocument()
  })

  it('tells her to copy it by hand when the clipboard fails', async () => {
    const writeText = vi.fn().mockRejectedValue(new Error('denied'))
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true })
    service.getAdminInvitesRequest.mockResolvedValue(page([]))
    service.createInviteRequest.mockResolvedValue({ id: 'i9', code: 'K7MQ2XW9TH', maxUses: 1 })
    open()

    fireEvent.click(await screen.findByRole('button', { name: 'Crear invitación' }))
    fireEvent.click(screen.getByRole('button', { name: 'Crear código' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Copiar enlace' }))

    expect(await screen.findByText(/cópialo a mano/)).toBeInTheDocument()
    expect(screen.getByTestId('invite-code')).toHaveTextContent('K7MQ2XW9TH')
  })

  it('rejects an out-of-range number of uses without calling the server', async () => {
    service.getAdminInvitesRequest.mockResolvedValue(page([]))
    open()

    fireEvent.click(await screen.findByRole('button', { name: 'Crear invitación' }))
    fireEvent.change(screen.getByLabelText('Usos'), { target: { value: '0' } })
    fireEvent.click(screen.getByRole('button', { name: 'Crear código' }))

    expect(await screen.findByText(/entre 1 y 1000/)).toBeInTheDocument()
    expect(service.createInviteRequest).not.toHaveBeenCalled()
  })

  it('revokes after confirming in the sheet, only for active codes', async () => {
    service.getAdminInvitesRequest.mockResolvedValue(page([invite(), invite({ id: 'i2', status: 'REVOKED', note: 'Vieja' })]))
    service.revokeInviteRequest.mockResolvedValue()
    open()

    await screen.findByText('Vieja')
    expect(screen.getAllByRole('button', { name: 'Revocar' })).toHaveLength(1)
    fireEvent.click(screen.getByRole('button', { name: 'Revocar' }))
    fireEvent.click(screen.getAllByRole('button', { name: 'Revocar' }).at(-1))

    await waitFor(() => expect(service.revokeInviteRequest).toHaveBeenCalledWith('i1'))
  })

  it('loads the next page with the opaque cursor', async () => {
    service.getAdminInvitesRequest
      .mockResolvedValueOnce(page([invite()], 'c1'))
      .mockResolvedValueOnce(page([invite({ id: 'i2', note: 'Otra' })]))
    open()

    fireEvent.click(await screen.findByRole('button', { name: 'Cargar más' }))
    expect(await screen.findByText('Otra')).toBeInTheDocument()
    expect(service.getAdminInvitesRequest).toHaveBeenLastCalledWith({ before: 'c1' })
  })
})
