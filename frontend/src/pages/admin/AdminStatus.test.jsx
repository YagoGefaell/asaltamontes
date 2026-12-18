import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { QueryClientProvider } from '@tanstack/react-query'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createQueryClient } from '../../lib/query/queryClient.js'
import { AdminOnlyGuard } from '../../app/guards/AdminOnlyGuard.jsx'
import AdminStatus from './AdminStatus.jsx'
import * as service from '../../features/admin/services/admin.service.js'

const session = vi.hoisted(() => ({ role: 'ADMIN' }))
vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: () => ({ currentUser: { username: 'yago', role: session.role } }) }))
vi.mock('../../features/admin/services/admin.service.js', () => ({
  getAdminStatsRequest: vi.fn(),
  getAdminInvitesRequest: vi.fn(),
}))

const stats = (over = {}) => ({
  generatedAt: new Date(Date.now() - 3 * 60 * 1000).toISOString(),
  now: { connectedUsers: 7 },
  users: { total: 12345, new7Days: 12, new30Days: 40, suspended: 2 },
  activity: { today: 30, last7Days: 90, last30Days: 400 },
  chat: { messagesToday: 55, messages7Days: 300 },
  events: { upcoming: 6, created7Days: 3, seatsTaken: 21 },
  communities: { total: 9, new30Days: 1 },
  moderation: { pendingReports: 4, unseenFeedback: 5, pendingVerifications: 6 },
  service: { version: '1.8.0', startedAt: '2026-11-10T08:00:00Z', diskFreeBytes: 50 * 1024 ** 3, diskTotalBytes: 100 * 1024 ** 3, webPushDevices: 8 },
  ...over,
})

function renderStatus() {
  return render(
    <MemoryRouter initialEntries={['/admin/status']}>
      <QueryClientProvider client={createQueryClient()}>
        <Routes>
          <Route path="/admin/reports" element={<p>cola de denuncias</p>} />
          <Route element={<AdminOnlyGuard />}>
            <Route path="/admin/status" element={<AdminStatus />} />
          </Route>
        </Routes>
      </QueryClientProvider>
    </MemoryRouter>,
  )
}

describe('Estado (T46c)', () => {
  beforeEach(() => {
    session.role = 'ADMIN'
    vi.clearAllMocks()
    service.getAdminInvitesRequest.mockResolvedValue({ items: [] })
  })

  it('shows the figures as tiles, how old they are and the help text of «conectadas»', async () => {
    service.getAdminStatsRequest.mockResolvedValue(stats())
    renderStatus()

    expect(await screen.findByText('Conectadas ahora')).toBeInTheDocument()
    expect(screen.getByText('7')).toBeInTheDocument()
    expect(screen.getByText(/con la app abierta/)).toBeInTheDocument()
    expect(screen.getByText('12.345')).toBeInTheDocument()
    expect(screen.getByText('Suspendidas')).toBeInTheDocument()
    expect(screen.getByText('1.8.0')).toBeInTheDocument()
    expect(screen.getByText('50 GB de 100 GB')).toBeInTheDocument()
    expect(screen.getByText('Actualizado hace 3 min')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Denuncias pendientes/ })).toHaveAttribute('href', '/admin/reports')
  })

  it('shows skeletons while loading', async () => {
    service.getAdminStatsRequest.mockReturnValue(new Promise(() => {}))
    renderStatus()
    expect(await screen.findByLabelText('Cargando cifras')).toBeInTheDocument()
  })

  it('refreshes by hand with the button', async () => {
    service.getAdminStatsRequest.mockResolvedValue(stats())
    renderStatus()
    await screen.findByText('Conectadas ahora')
    expect(service.getAdminStatsRequest).toHaveBeenCalledTimes(1)

    fireEvent.click(screen.getByRole('button', { name: /Refrescar/ }))
    await waitFor(() => expect(service.getAdminStatsRequest).toHaveBeenCalledTimes(2))
  })

  it('shows an error with «Reintentar» and recovers', async () => {
    service.getAdminStatsRequest.mockRejectedValueOnce(Object.assign(new Error('x'), { status: 500 })).mockRejectedValueOnce(Object.assign(new Error('x'), { status: 500 }))
    service.getAdminStatsRequest.mockResolvedValue(stats())
    renderStatus()

    expect(await screen.findByRole('alert', {}, { timeout: 4000 })).toHaveTextContent('No se han podido cargar las cifras.')
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('Conectadas ahora')).toBeInTheDocument()
  })

  it('has no «Estado» for a moderator: she goes back to the reports', async () => {
    session.role = 'MODERATOR'
    renderStatus()

    expect(await screen.findByText('cola de denuncias')).toBeInTheDocument()
    expect(service.getAdminStatsRequest).not.toHaveBeenCalled()
  })

  it('tells her she has no access if the server answers 403', async () => {
    service.getAdminStatsRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 403 }))
    renderStatus()

    expect(await screen.findByRole('alert', {}, { timeout: 4000 })).toHaveTextContent('No tienes acceso a esta sección.')
    expect(screen.queryByRole('button', { name: 'Reintentar' })).toBeNull()
  })
})
