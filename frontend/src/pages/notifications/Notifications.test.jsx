import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Notifications from './Notifications.jsx'
import { NotificationsContext } from '../../features/notifications/hooks/notifications.context'
import i18n from '../../i18n/index.js'

vi.mock('../../shared/components/FollowUserButton', () => ({
  default: ({ userId, initialIsFollowing, initialIsRequested, isPrivate, followLabel }) => (
    <button type="button" data-private={String(Boolean(isPrivate))}>
      {initialIsFollowing ? 'Siguiendo' : initialIsRequested ? 'Solicitado' : followLabel} {userId}
    </button>
  ),
}))

const getFollowRequestsRequest = vi.hoisted(() => vi.fn())
vi.mock('../../features/users/services/users.service', () => ({ getFollowRequestsRequest }))

const actions = { loadMore: vi.fn(), refresh: vi.fn(), markRead: vi.fn(), markAllRead: vi.fn() }

function renderPage(value) {
  return render(
    <MemoryRouter initialEntries={['/notifications']}>
      <NotificationsContext.Provider value={{ unreadCount: 0, items: [], hasMore: false, loading: false, error: null, ...actions, ...value }}>
        <Routes>
          <Route path="/notifications" element={<Notifications />} />
          <Route path="/events/:id" element={<p>detalle del evento</p>} />
        </Routes>
      </NotificationsContext.Provider>
    </MemoryRouter>,
  )
}

const follower = {
  id: 'n1', type: 'NEW_FOLLOWER', actor: { username: 'ana', fullName: 'Ana Ruiz' }, target: { type: 'USER', ref: 'ana' },
  payload: {}, readAt: null, createdAt: new Date().toISOString(),
}
const cancelled = {
  id: 'n2', type: 'EVENT_CANCELLED', actor: null, target: { type: 'EVENT', ref: 'ev-1' },
  payload: { title: 'Trail', reason: 'Viento' }, readAt: '2026-10-27T10:00:00Z', createdAt: new Date().toISOString(),
}

describe('Notifications page', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getFollowRequestsRequest.mockResolvedValue({ totalElements: 0, content: [] })
  })

  it('speaks English when the interface is in English (T131)', () => {
    i18n.changeLanguage('en')
    renderPage({ items: [follower, cancelled], unreadCount: 1 })
    expect(screen.getByRole('heading', { level: 1, name: 'Notifications' })).toBeInTheDocument()
    expect(screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)).toEqual(['New', 'Earlier'])
    expect(screen.getByText('Ana Ruiz started following you')).toBeInTheDocument()
    expect(screen.getByText('«Trail» has been cancelled')).toBeInTheDocument()
    expect(screen.getAllByText('now')).toHaveLength(2)
  })

  it('groups them into «Nuevas» and «Anteriores» only when there are both (T117)', () => {
    const { unmount } = renderPage({ items: [follower, cancelled], unreadCount: 1 })
    expect(screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)).toEqual(['Nuevas', 'Anteriores'])
    expect(screen.getByRole('heading', { name: 'Nuevas' }).closest('section').textContent).toContain('Ana Ruiz ha empezado a seguirte')
    expect(screen.getByRole('heading', { name: 'Anteriores' }).closest('section').textContent).toContain('«Trail» se ha cancelado')
    unmount()

    renderPage({ items: [cancelled] })
    expect(screen.queryAllByRole('heading', { level: 2 })).toHaveLength(0)
  })

  it('a quedada with nobody behind it gets a calendar icon, not the yellow bell (T117)', () => {
    const { container } = renderPage({ items: [cancelled] })
    const icon = container.querySelector('.notif-icon')
    expect(icon.querySelector('svg')).toBeTruthy()
    expect(icon.textContent).not.toContain('🔔')
  })

  it('a group shows the count in the text, two avatars and no follow button, and opens the followers list (T40c2)', () => {
    const ana = { username: 'ana', fullName: 'Ana Ruiz' }
    const group = { ...follower, id: 'g1', actorCount: 100, actor: ana, recentActors: [ana, { username: 'marta', fullName: 'Marta' }] }
    const { container } = renderPage({ items: [group] })

    expect(screen.getByText('Ana Ruiz y 99 personas más han empezado a seguirte')).toBeTruthy()
    expect(container.querySelectorAll('.notif-stack .avatar')).toHaveLength(2)
    expect(screen.queryByText(/Seguir también/)).toBeNull()

    fireEvent.click(screen.getByText('Ana Ruiz y 99 personas más han empezado a seguirte'))
    expect(actions.markRead).toHaveBeenCalledWith(group)
  })

  it('shows the empty state', () => {
    renderPage({})
    expect(screen.getByText('No tienes notificaciones')).toBeTruthy()
  })

  it('lists them and keeps the new ones highlighted while marking everything as read on entering', () => {
    renderPage({ items: [follower, cancelled], unreadCount: 1 })

    expect(screen.getByText('Ana Ruiz ha empezado a seguirte')).toBeTruthy()
    expect(screen.getByText('«Trail» se ha cancelado')).toBeTruthy()
    expect(screen.getByText('Ana Ruiz ha empezado a seguirte').closest('li').className).toContain('unread')
    expect(screen.getByText('«Trail» se ha cancelado').closest('li').className).not.toContain('unread')
    expect(actions.markAllRead).toHaveBeenCalledTimes(1)
    expect(screen.queryByRole('button', { name: 'Marcar todas como leídas' })).toBeNull()
  })

  describe('follow requests (T40b)', () => {
    const request = {
      id: 'n3', type: 'FOLLOW_REQUEST', actor: { username: 'bea', fullName: 'Bea Gil' },
      target: { type: 'USER', ref: 'bea' }, payload: {}, readAt: null, createdAt: new Date().toISOString(),
    }

    it('keeps the requests out of the list; they come as one row with the real total', async () => {
      getFollowRequestsRequest.mockResolvedValue({ totalElements: 5, content: [{ username: 'ana_trail', fullName: 'Ana Trail' }] })
      renderPage({ items: [request, follower] })

      expect(screen.queryByText('Bea Gil quiere seguirte')).toBeNull()
      expect(screen.queryByRole('button', { name: /solicitud de bea/ })).toBeNull()
      expect(screen.getByText('Ana Ruiz ha empezado a seguirte')).toBeTruthy()

      const row = await screen.findByRole('link', { name: /Solicitudes de seguimiento, 5/ })
      expect(row.getAttribute('href')).toBe('/notifications/requests')
      expect(screen.getByText('ana_trail y 4 más')).toBeTruthy()
      expect(getFollowRequestsRequest).toHaveBeenCalledWith(0, 1)
    })

    it('shows the only requester by name, and nothing at all with no pending requests', async () => {
      getFollowRequestsRequest.mockResolvedValue({ totalElements: 1, content: [{ username: 'ana_trail' }] })
      const { unmount } = renderPage({ items: [follower] })
      expect(await screen.findByText('ana_trail')).toBeTruthy()
      unmount()

      getFollowRequestsRequest.mockResolvedValue({ totalElements: 0, content: [] })
      renderPage({ items: [follower] })
      await waitFor(() => expect(getFollowRequestsRequest).toHaveBeenCalledTimes(2))
      expect(screen.queryByText('Solicitudes de seguimiento')).toBeNull()
    })

    it('does not say there are no notifications while somebody waits for an answer', async () => {
      getFollowRequestsRequest.mockResolvedValue({ totalElements: 1, content: [{ username: 'ana_trail' }] })
      renderPage({ items: [] })
      expect(await screen.findByText('Solicitudes de seguimiento')).toBeTruthy()
      expect(screen.queryByText('No tienes notificaciones')).toBeNull()
    })

    it('still clears the counter when the only unread ones are requests', () => {
      getFollowRequestsRequest.mockResolvedValue({ totalElements: 0, content: [] })
      renderPage({ items: [request], unreadCount: 1 })
      expect(actions.markAllRead).toHaveBeenCalledTimes(1)
    })
  })

  it('does not mark them again when marking failed and the refresh brings the same ones back (BUG-207)', () => {
    const page = (value) => (
      <MemoryRouter initialEntries={['/notifications']}>
        <NotificationsContext.Provider value={{ unreadCount: 0, items: [], hasMore: false, loading: false, error: null, ...actions, ...value }}>
          <Notifications />
        </NotificationsContext.Provider>
      </MemoryRouter>
    )
    const { rerender } = render(page({ items: [follower], unreadCount: 1 }))
    expect(actions.markAllRead).toHaveBeenCalledTimes(1)

    // Optimistic update, then the failed request refreshes and the same unread one is back
    rerender(page({ items: [{ ...follower, readAt: new Date().toISOString() }], unreadCount: 0 }))
    rerender(page({ items: [follower], unreadCount: 1 }))
    expect(actions.markAllRead).toHaveBeenCalledTimes(1)

    // A new one arrives: that one is marked
    rerender(page({ items: [{ ...follower, id: 'n3' }, follower], unreadCount: 2 }))
    expect(actions.markAllRead).toHaveBeenCalledTimes(2)
  })

  it('does not mark anything when nothing is unread', () => {
    renderPage({ items: [cancelled] })
    expect(actions.markAllRead).not.toHaveBeenCalled()
  })

  it('a new follower gets a follow-back button, or "Siguiendo" if already followed', () => {
    const followed = { ...follower, id: 'n3', actor: { ...follower.actor, username: 'bea', followedByMe: true } }
    renderPage({ items: [follower, followed, cancelled] })

    expect(screen.getByText('Seguir también ana')).toBeTruthy()
    expect(screen.getByText('Siguiendo bea')).toBeTruthy()
    expect(screen.getAllByText(/Seguir también|Siguiendo/)).toHaveLength(2)
  })

  it('an old new-follower notice has no follow-back button (T113)', () => {
    const old = { ...follower, id: 'n5', createdAt: new Date(Date.now() - 40 * 24 * 60 * 60 * 1000).toISOString() }
    renderPage({ items: [old] })

    expect(screen.queryByText(/Seguir también/)).toBeNull()
  })

  it('a follow-back to a private profile already asked for says so (BUG-102)', () => {
    const requested = { ...follower, id: 'n4', actor: { ...follower.actor, username: 'cris', followRequestedByMe: true, privateProfile: true } }
    renderPage({ items: [requested] })

    expect(screen.getByText('Solicitado cris')).toHaveAttribute('data-private', 'true')
  })

  it('a click marks it as read and goes to its target', () => {
    renderPage({ items: [cancelled] })

    fireEvent.click(screen.getByText('«Trail» se ha cancelado'))

    expect(actions.markRead).toHaveBeenCalledWith(cancelled)
    expect(screen.getByText('detalle del evento')).toBeTruthy()
  })

  it('"Cargar más" asks for the next page', () => {
    renderPage({ items: [cancelled], hasMore: true })
    fireEvent.click(screen.getByText('Cargar más'))
    expect(actions.loadMore).toHaveBeenCalled()
  })

  it('shows a load error with a retry', () => {
    renderPage({ error: 'Sin conexión' })
    expect(screen.getByRole('alert').textContent).toContain('Sin conexión')
    fireEvent.click(screen.getByText('Reintentar'))
    expect(actions.refresh).toHaveBeenCalled()
  })

  it('loads with the shape of the rows and no empty state (T70c)', () => {
    getFollowRequestsRequest.mockReturnValue(new Promise(() => {}))
    renderPage({ loading: true })
    expect(screen.getByRole('status', { name: 'Cargando notificaciones' })).toBeTruthy()
    expect(screen.queryByText('No tienes notificaciones')).toBeNull()
  })
})
