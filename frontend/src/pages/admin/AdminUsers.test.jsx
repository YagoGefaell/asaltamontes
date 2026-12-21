import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { QueryClientProvider } from '@tanstack/react-query'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createQueryClient } from '../../lib/query/queryClient.js'
import { AdminOnlyGuard } from '../../app/guards/AdminOnlyGuard.jsx'
import AdminUsers from './AdminUsers.jsx'
import AdminUserDetail from './AdminUserDetail.jsx'
import * as service from '../../features/admin/services/admin.service.js'

const session = vi.hoisted(() => ({ role: 'ADMIN' }))
vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: () => ({ currentUser: { username: 'yago', role: session.role } }) }))
vi.mock('../../features/admin/services/admin.service.js', () => ({
  getAdminUsersRequest: vi.fn(),
  getAdminUserRequest: vi.fn(),
  unsuspendUserRequest: vi.fn(),
  suspendUserRequest: vi.fn(),
  verifyUserRequest: vi.fn(),
  unverifyUserRequest: vi.fn(),
  getAdminInvitesRequest: vi.fn(),
}))

const row = (over = {}) => ({
  username: 'ana',
  fullName: 'Ana Pérez',
  avatarUrl: null,
  role: 'USER',
  status: 'ACTIVE',
  createdAt: '2026-10-01T10:00:00Z',
  lastActiveOn: null,
  communities: 2,
  eventsOrganized: 1,
  ...over,
})

const detail = (over = {}) => ({
  ...row(),
  email: 'ana@example.com',
  emailVerified: true,
  signInMethod: 'GOOGLE',
  followers: 5,
  following: 6,
  reports: { total: 3, open: 1 },
  suspensions: [{ action: 'USER_SUSPENDED', at: '2026-11-01T10:00:00Z', note: 'Spam repetido' }],
  ...over,
})

function renderUsers(path = '/admin/users') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <QueryClientProvider client={createQueryClient()}>
        <Routes>
          <Route path="/admin/reports" element={<p>cola de denuncias</p>} />
          <Route element={<AdminOnlyGuard />}>
            <Route path="/admin/users" element={<AdminUsers />} />
            <Route path="/admin/users/:username" element={<AdminUserDetail />} />
          </Route>
        </Routes>
      </QueryClientProvider>
    </MemoryRouter>,
  )
}

describe('Usuarias (T46c)', () => {
  beforeEach(() => {
    session.role = 'ADMIN'
    vi.clearAllMocks()
    service.getAdminInvitesRequest.mockResolvedValue({ items: [] })
  })

  it('lists users without any email and links each one to her detail', async () => {
    service.getAdminUsersRequest.mockResolvedValue({
      items: [row(), row({ username: 'bea', fullName: null, status: 'SUSPENDED', role: 'MODERATOR' })],
      nextBefore: null,
    })
    renderUsers()

    expect(await screen.findByText('Ana Pérez')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Ana Pérez/ })).toHaveAttribute('href', '/admin/users/ana')
    expect(screen.getByText(/· Suspendida/)).toBeInTheDocument()
    expect(screen.getByText(/Moderadora/)).toBeInTheDocument()
    expect(document.body.textContent).not.toMatch(/@example\.com/)
  })

  it('shows skeletons, then the empty text without a button', async () => {
    service.getAdminUsersRequest.mockResolvedValue({ items: [], nextBefore: null })
    renderUsers()
    expect(await screen.findByText('Todavía no hay usuarias')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Crear|Invitar/ })).toBeNull()
  })

  it('shows an error with «Reintentar»', async () => {
    service.getAdminUsersRequest.mockRejectedValueOnce(Object.assign(new Error('x'), { status: 500 })).mockRejectedValueOnce(Object.assign(new Error('x'), { status: 500 }))
    service.getAdminUsersRequest.mockResolvedValue({ items: [row()], nextBefore: null })
    renderUsers()

    expect(await screen.findByRole('alert', {}, { timeout: 4000 })).toHaveTextContent('No se han podido cargar las usuarias.')
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('Ana Pérez')).toBeInTheDocument()
  })

  it('searches (debounced) and filters by status, starting again from the first page', async () => {
    service.getAdminUsersRequest.mockResolvedValue({ items: [row()], nextBefore: null })
    renderUsers()
    await screen.findByText('Ana Pérez')

    fireEvent.change(screen.getByRole('searchbox', { name: 'Buscar usuarias' }), { target: { value: 'be' } })
    await waitFor(() => expect(service.getAdminUsersRequest).toHaveBeenCalledWith(expect.objectContaining({ q: 'be' })))

    fireEvent.click(screen.getByRole('button', { name: 'Suspendidas' }))
    await waitFor(() =>
      expect(service.getAdminUsersRequest).toHaveBeenCalledWith(expect.objectContaining({ q: 'be', status: 'SUSPENDED' })),
    )
    expect(screen.getByRole('button', { name: 'Suspendidas' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('loads the next page with the opaque cursor', async () => {
    service.getAdminUsersRequest
      .mockResolvedValueOnce({ items: [row()], nextBefore: 'CURSOR1' })
      .mockResolvedValueOnce({ items: [row({ username: 'carla', fullName: 'Carla' })], nextBefore: null })
    renderUsers()
    await screen.findByText('Ana Pérez')

    fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
    expect(await screen.findByText('Carla')).toBeInTheDocument()
    expect(service.getAdminUsersRequest).toHaveBeenLastCalledWith(expect.objectContaining({ cursor: 'CURSOR1' }))
  })

  it('has no «Usuarias» for a moderator', async () => {
    session.role = 'MODERATOR'
    renderUsers()
    expect(await screen.findByText('cola de denuncias')).toBeInTheDocument()
    expect(service.getAdminUsersRequest).not.toHaveBeenCalled()
  })
})

describe('Detalle de usuaria (T46c)', () => {
  beforeEach(() => {
    session.role = 'ADMIN'
    vi.clearAllMocks()
    service.getAdminInvitesRequest.mockResolvedValue({ items: [] })
  })

  it('shows the email and the data only the detail has', async () => {
    service.getAdminUserRequest.mockResolvedValue(detail())
    renderUsers('/admin/users/ana')

    expect(await screen.findByText('ana@example.com')).toBeInTheDocument()
    expect(screen.getByText('Google')).toBeInTheDocument()
    expect(screen.getByText('Spam repetido', { exact: false })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '1 abiertas' })).toHaveAttribute('href', '/admin/reports')
    expect(screen.queryByRole('button', { name: 'Reactivar cuenta' })).toBeNull()
    expect(screen.getByRole('button', { name: 'Suspender cuenta' })).toBeInTheDocument()
  })

  it('suspends straight from the detail after choosing how long, without a report (D-044)', async () => {
    service.getAdminUserRequest.mockResolvedValue(detail())
    service.suspendUserRequest.mockResolvedValue(undefined)
    renderUsers('/admin/users/ana')

    fireEvent.click(await screen.findByRole('button', { name: 'Suspender cuenta' }))
    fireEvent.click(screen.getByRole('button', { name: '30 días' }))
    fireEvent.change(screen.getByLabelText('Nota (opcional)'), { target: { value: ' Spam ' } })
    fireEvent.click(screen.getByRole('button', { name: 'Suspender' }))

    await waitFor(() => expect(service.suspendUserRequest).toHaveBeenCalledWith('ana', { days: 30, permanent: false }, 'Spam'))
    expect(await screen.findByRole('button', { name: 'Reactivar cuenta' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Suspender cuenta' })).toBeNull()
    expect(screen.getByText('30 días: Spam', { exact: false })).toBeInTheDocument()
  })

  it('paints the length of past suspensions in Spanish (BUG-212)', async () => {
    service.getAdminUserRequest.mockResolvedValue(detail({
      suspensions: [
        { action: 'USER_SUSPENDED', at: '2026-11-03T10:00:00Z', note: 'permanent: Acoso' },
        { action: 'USER_SUSPENDED', at: '2026-11-02T10:00:00Z', note: '1 days' },
        { action: 'USER_SUSPENDED', at: '2026-11-01T10:00:00Z', note: '7 days' },
      ],
    }))
    renderUsers('/admin/users/ana')

    expect(await screen.findByText('Permanente: Acoso', { exact: false })).toBeInTheDocument()
    expect(screen.getByText('1 día', { exact: false })).toBeInTheDocument()
    expect(screen.getByText('7 días', { exact: false })).toBeInTheDocument()
    expect(screen.queryByText(/permanent|days/)).toBeNull()
  })

  it('a bad number of days is caught before sending, and a refusal is shown in the sheet', async () => {
    service.getAdminUserRequest.mockResolvedValue(detail())
    service.suspendUserRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 403 }))
    renderUsers('/admin/users/ana')

    fireEvent.click(await screen.findByRole('button', { name: 'Suspender cuenta' }))
    fireEvent.change(screen.getByLabelText('Días'), { target: { value: '0' } })
    fireEvent.click(screen.getByRole('button', { name: 'Suspender' }))
    expect(await screen.findByText(/entre 1 y 3650/)).toBeInTheDocument()
    expect(service.suspendUserRequest).not.toHaveBeenCalled()

    fireEvent.click(screen.getByRole('button', { name: 'Permanente' }))
    fireEvent.click(screen.getByRole('button', { name: 'Suspender' }))
    expect(await screen.findByText('No puedes suspender a esta cuenta.')).toBeInTheDocument()
    expect(service.suspendUserRequest).toHaveBeenCalledWith('ana', expect.objectContaining({ permanent: true }), '')
  })

  it('offers no suspension for an administrator', async () => {
    service.getAdminUserRequest.mockResolvedValue(detail({ role: 'ADMIN' }))
    renderUsers('/admin/users/ana')

    expect(await screen.findByText('ana@example.com')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Suspender cuenta' })).toBeNull()
  })

  it('reactivates a suspended account after confirming, and refreshes her', async () => {
    service.getAdminUserRequest
      .mockResolvedValueOnce(detail({ status: 'SUSPENDED' }))
      .mockResolvedValue(detail({ status: 'ACTIVE' }))
    service.unsuspendUserRequest.mockResolvedValue(undefined)
    renderUsers('/admin/users/ana')

    fireEvent.click(await screen.findByRole('button', { name: 'Reactivar cuenta' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Reactivar' }))

    await waitFor(() => expect(service.unsuspendUserRequest).toHaveBeenCalledWith('ana'))
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Reactivar cuenta' })).toBeNull())
  })

  it('shows the error inside the sheet when reactivating fails', async () => {
    service.getAdminUserRequest.mockResolvedValue(detail({ status: 'SUSPENDED' }))
    service.unsuspendUserRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 500 }))
    renderUsers('/admin/users/ana')

    fireEvent.click(await screen.findByRole('button', { name: 'Reactivar cuenta' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Reactivar' }))
    expect(await screen.findByText(/No se ha podido reactivar/)).toBeInTheDocument()
  })

  it('gives the ✓ after confirming, and takes it away (T77)', async () => {
    service.getAdminUserRequest.mockResolvedValue(detail())
    service.verifyUserRequest.mockResolvedValue(undefined)
    service.unverifyUserRequest.mockResolvedValue(undefined)
    renderUsers('/admin/users/ana')

    fireEvent.click(await screen.findByRole('button', { name: 'Verificar cuenta' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Verificar' }))
    await waitFor(() => expect(service.verifyUserRequest).toHaveBeenCalledWith('ana'))
    expect(await screen.findByRole('img', { name: 'Verificada' })).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Quitar verificación' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Quitar' }))
    await waitFor(() => expect(service.unverifyUserRequest).toHaveBeenCalledWith('ana'))
    expect(await screen.findByRole('button', { name: 'Verificar cuenta' })).toBeInTheDocument()
    expect(screen.queryByRole('img', { name: 'Verificada' })).toBeNull()
  })

  it('shows a conflict on the ✓ inside the sheet', async () => {
    service.getAdminUserRequest.mockResolvedValue(detail({ verified: true }))
    service.unverifyUserRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 409 }))
    renderUsers('/admin/users/ana')

    fireEvent.click(await screen.findByRole('button', { name: 'Quitar verificación' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Quitar' }))
    expect(await screen.findByText('Esta cuenta ya no está verificada.')).toBeInTheDocument()
  })

  it('says she does not exist on 404', async () => {
    service.getAdminUserRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 404 }))
    renderUsers('/admin/users/nadie')
    expect(await screen.findByRole('alert', {}, { timeout: 4000 })).toHaveTextContent('Esta usuaria no existe.')
  })
})
