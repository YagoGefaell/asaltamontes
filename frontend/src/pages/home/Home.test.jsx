import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Home from './Home.jsx'
import { NotificationsContext } from '../../features/notifications/hooks/notifications.context'
import { ConversationsContext } from '../../features/messages/hooks/conversations.context'
import { getRecommendedCommunitiesRequest } from '../../features/communities/services/communities.service'
import { getFeedRequest } from '../../features/posts/services/posts.service'
import { getRecommendedUsersRequest } from '../../features/users/services/users.service'
import i18n from '../../i18n/index.js'

vi.mock('../../features/communities/services/communities.service', () => ({
  getRecommendedCommunitiesRequest: vi.fn(),
}))
vi.mock('../../features/users/services/users.service', () => ({ getRecommendedUsersRequest: vi.fn() }))
vi.mock('../../features/posts/services/posts.service', () => ({ getFeedRequest: vi.fn() }))
vi.mock('../../features/posts/components/PostCard', () => ({ default: ({ post }) => <article data-testid="post">{post.body}</article> }))
vi.mock('../../shared/components/FollowUserButton', () => ({ default: () => <button>Seguir</button> }))
vi.mock('../../shared/components/CommunityJoinButton', () => ({ default: () => <button>Unirse</button> }))
vi.mock('../../shared/components/CommunityRequestButton', () => ({ default: () => <button>Solicitar</button> }))
vi.mock('../../features/events/components/UpcomingNearStrip', () => ({ default: () => <section data-testid="upcoming" /> }))
const upcoming = { events: [], hasZone: true, loading: false, error: null, reload: () => {} }
vi.mock('../../features/events/hooks/useUpcomingNear', () => ({ useUpcomingNear: () => upcoming }))
vi.mock('../../features/push/PushPermissionCard', () => ({ default: () => <div data-testid="push-card" /> }))
vi.mock('../../features/events/components/PendingAttendanceCards', () => ({ default: () => <div data-testid="pending-attendance" /> }))

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  upcoming.events = []
  getRecommendedCommunitiesRequest.mockResolvedValue({ items: [], nextBefore: null })
  getRecommendedUsersRequest.mockResolvedValue({ items: [], nextBefore: null })
  getFeedRequest.mockResolvedValue({ items: [], nextBefore: null })
})

function renderHome({ notifications = 0, messages = 0 } = {}) {
  return render(
    <MemoryRouter>
      <ConversationsContext.Provider value={{ totalUnreadCount: messages }}>
        <NotificationsContext.Provider value={{ unreadCount: notifications }}>
          <Home />
        </NotificationsContext.Provider>
      </ConversationsContext.Provider>
    </MemoryRouter>,
  )
}

describe('Home (T59b)', () => {
  it('puts «Próximas cerca de ti» among the posts, after the 3rd, like the suggestions (PR 405)', async () => {
    upcoming.events = [{ id: 'e1' }]
    getFeedRequest.mockResolvedValue({ items: [1, 2, 3, 4].map((n) => ({ id: `p${n}`, body: `Post ${n}` })), nextBefore: null })
    renderHome()
    const posts = await screen.findAllByTestId('post')
    const strip = screen.getByTestId('upcoming')
    expect(posts[2].compareDocumentPosition(strip) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(strip.compareDocumentPosition(posts[3]) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('with an empty feed, still shows the events near her', async () => {
    upcoming.events = [{ id: 'e1' }]
    renderHome()
    expect(await screen.findByTestId('upcoming')).toBeTruthy()
  })

  it('asks for nothing the first time: the notifications card waits for the next visit', () => {
    const first = renderHome()
    expect(screen.queryByTestId('push-card')).toBeNull()
    first.unmount()
    renderHome()
    expect(screen.getByTestId('push-card')).toBeTruthy()
  })
})

describe('Home content (T29i)', () => {
  it('does not repeat the user communities: they live in the Comunidades tab', () => {
    renderHome()
    expect(screen.queryByText('Tus comunidades')).toBeNull()
  })
})

describe('Home header', () => {
  it('links to notifications and messages without counters at zero', () => {
    renderHome()
    expect(screen.getByRole('link', { name: 'Notificaciones' })).toHaveAttribute('href', '/notifications')
    expect(screen.getByRole('link', { name: 'Mensajes' })).toHaveAttribute('href', '/messages')
    expect(document.querySelector('.count-badge')).toBeNull()
  })

  it('shows each counter with an accessible label', () => {
    renderHome({ notifications: 4, messages: 2 })
    expect(screen.getByRole('link', { name: 'Notificaciones, 4 sin leer' })).toBeTruthy()
    expect(screen.getByRole('link', { name: 'Mensajes, 2 sin leer' })).toBeTruthy()
  })

  it('uses a dot for notifications and for messages, with the number in the accessible name (D-053.6)', () => {
    renderHome({ notifications: 10, messages: 25 })
    const notifications = screen.getByRole('link', { name: 'Notificaciones, 10 sin leer' })
    const messages = screen.getByRole('link', { name: 'Mensajes, 25 sin leer' })
    for (const link of [notifications, messages]) {
      const dot = link.querySelector('.count-badge--dot')
      expect(dot).toBeTruthy()
      expect(dot.textContent).toBe('')
    }
    expect(messages.querySelector('.count-badge--number')).toBeNull()
  })
})

describe('Home: crear publicación', () => {
  it('has no + of its own: creating is the + of the bar (T63)', () => {
    renderHome()
    expect(screen.queryByRole('link', { name: 'Nueva publicación' })).toBeNull()
  })

  it('has no logo: the search on the left, notifications and messages on the right (T29al, T63)', () => {
    renderHome()
    expect(screen.queryByRole('img', { name: 'Asaltamontes Female' })).toBeNull()
    expect(screen.getByRole('heading', { level: 1, name: 'Inicio' })).toBeTruthy()
    const header = document.querySelector('.page-header')
    const order = [...header.querySelectorAll('a')].map((link) => link.getAttribute('aria-label'))
    expect(order).toEqual(['Buscar', 'Notificaciones', 'Mensajes'])
    expect(screen.getByRole('link', { name: 'Buscar' }).closest('.page-header__actions--leading')).toBeTruthy()
  })
})

describe('Home content', () => {
  it('is for posts: an empty feed with no empty state (T86b, D-053.2), no search shortcut, no events and no made-up posts', async () => {
    renderHome()
    await waitFor(() => expect(getFeedRequest).toHaveBeenCalled())
    await waitFor(() => expect(screen.queryByTestId('home-skeleton')).toBeNull())
    expect(screen.queryByText(/Aún no hay publicaciones/)).toBeNull()
    expect(document.querySelector('.empty-state, .empty-note')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Explorar comunidades' })).toBeNull()
    expect(screen.queryByText(/quedadas/i)).toBeNull()
    expect(document.querySelector('.stories, .post-card, .home-composer')).toBeNull()
  })

  it('shows titled rows of users to follow and communities she is not in', async () => {
    getRecommendedUsersRequest.mockResolvedValue({ items: [{ username: 'cris', fullName: 'Cris Gil', isFollowing: false }], nextBefore: null })
    getRecommendedCommunitiesRequest.mockResolvedValue({ items: [
      { id: 'c2', name: 'Valkirias', slug: 'valkirias', city: 'Madrid', role: null },
    ], nextBefore: null })
    getFeedRequest.mockResolvedValue({ items: posts(0, 11), nextBefore: null })
    renderHome()
    expect(await screen.findByRole('link', { name: /Cris Gil/ })).toHaveAttribute('href', '/users/cris')
    expect(await screen.findByRole('link', { name: /Valkirias/ })).toHaveAttribute('href', '/communities/valkirias')
    expect(document.querySelectorAll('.home-rail')).toHaveLength(2)
    expect(screen.getByRole('heading', { name: 'Usuarias para seguir' })).toBeTruthy()
    expect(screen.getByRole('heading', { name: 'Comunidades recomendadas' })).toBeTruthy()
  })

  it('speaks English when the interface is in English (T131)', async () => {
    i18n.changeLanguage('en')
    getRecommendedUsersRequest.mockResolvedValue({ items: [{ username: 'cris', fullName: 'Cris Gil', isFollowing: false }], nextBefore: null })
    getRecommendedCommunitiesRequest.mockResolvedValue({ items: [
      { id: 'c2', name: 'Valkirias', slug: 'valkirias', city: null, memberCount: 3, role: null },
    ], nextBefore: null })
    getFeedRequest.mockResolvedValue({ items: posts(0, 11), nextBefore: null })
    renderHome({ messages: 2 })
    expect(await screen.findByRole('heading', { name: 'People to follow' })).toBeTruthy()
    expect(await screen.findByRole('heading', { name: 'Recommended communities' })).toBeTruthy()
    expect(screen.getByText('3 members')).toBeTruthy()
    expect(screen.getByRole('link', { name: 'Messages, 2 unread' })).toBeTruthy()
  })
})

const posts = (from, to) => Array.from({ length: to - from }, (_, i) => ({ id: `p${from + i}`, body: `Post ${from + i}` }))

describe('Home feed (T22c)', () => {
  it('hides the communities row, without breaking the feed, when recommendations fail', async () => {
    getRecommendedCommunitiesRequest.mockRejectedValue(new Error('429'))
    getFeedRequest.mockResolvedValue({ items: posts(0, 6).map((p, i) => (i === 0 ? { ...p, body: 'Hola' } : p)), nextBefore: null })
    renderHome()
    expect(await screen.findByText('Hola')).toBeTruthy()
    expect(screen.queryByRole('heading', { name: 'Comunidades recomendadas' })).toBeNull()
  })

  it('hides the users row, without breaking the feed, when recommendations fail', async () => {
    getRecommendedUsersRequest.mockRejectedValue(new Error('429'))
    getFeedRequest.mockResolvedValue({ items: posts(0, 6).map((p, i) => (i === 0 ? { ...p, body: 'Hola' } : p)), nextBefore: null })
    renderHome()
    expect(await screen.findByText('Hola')).toBeTruthy()
    expect(await screen.findByRole('heading', { name: 'Comunidades recomendadas' })).toBeTruthy()
    expect(screen.queryByRole('heading', { name: 'Usuarias para seguir' })).toBeNull()
  })

  it('shows no users row when there are no recommendations', async () => {
    getRecommendedUsersRequest.mockResolvedValue({ items: [], nextBefore: null })
    getFeedRequest.mockResolvedValue({ items: posts(0, 6).map((p, i) => (i === 0 ? { ...p, body: 'Hola' } : p)), nextBefore: null })
    renderHome()
    expect(await screen.findByRole('heading', { name: 'Comunidades recomendadas' })).toBeTruthy()
    expect(screen.queryByRole('heading', { name: 'Usuarias para seguir' })).toBeNull()
  })

  const rows = () => [...document.querySelectorAll('.home-section__title')].map((t) => t.textContent)

  beforeEach(() => {
    getRecommendedUsersRequest.mockResolvedValue({ items: [{ username: 'cris', fullName: 'Cris Gil' }], nextBefore: null })
    getRecommendedCommunitiesRequest.mockResolvedValue({ items: [{ id: 'c2', name: 'Valkirias', slug: 'valkirias', role: null }], nextBefore: null })
  })

  const layoutOf = () => {
    const children = [...document.querySelector('.home-container').children].map((el) => el.dataset.testid ?? el.className)
    return children.filter((c) => c === 'post' || c.includes('home-section')).map((c) => (c === 'post' ? 'p' : 'S')).join('')
  }

  it('interleaves rows from 6 posts on: after the 3rd, then every 7, users then communities', async () => {
    getFeedRequest.mockResolvedValue({ items: posts(0, 20), nextBefore: null })
    renderHome()
    expect(await screen.findAllByTestId('post')).toHaveLength(20)
    await screen.findByRole('link', { name: /Valkirias/ })
    expect(layoutOf()).toBe('pppSpppppppSpppppppSppp')
    expect(rows()).toEqual(['Usuarias para seguir', 'Comunidades recomendadas', 'Usuarias para seguir'])
  })

  it('with fewer than 6 posts there are no rows, not even closing the page', async () => {
    getFeedRequest.mockResolvedValue({ items: posts(0, 5), nextBefore: null })
    renderHome()
    expect(await screen.findAllByTestId('post')).toHaveLength(5)
    await waitFor(() => expect(getRecommendedCommunitiesRequest).toHaveBeenCalled())
    expect(document.querySelector('.home-section')).toBeNull()
  })

  it('with an empty feed, Home offers one row of users to follow', async () => {
    renderHome()
    expect(await screen.findByRole('heading', { name: 'Usuarias para seguir' })).toBeTruthy()
    expect(rows()).toEqual(['Usuarias para seguir'])
  })

  it('with an empty feed and no people to suggest, offers communities', async () => {
    getRecommendedUsersRequest.mockResolvedValue({ items: [], nextBefore: null })
    renderHome()
    expect(await screen.findByRole('heading', { name: 'Comunidades recomendadas' })).toBeTruthy()
    expect(rows()).toEqual(['Comunidades recomendadas'])
  })

  it('asks for the next page with the cursor on "Cargar más"', async () => {
    getFeedRequest.mockResolvedValueOnce({ items: posts(0, 2), nextBefore: 'c1' })
    getFeedRequest.mockResolvedValueOnce({ items: posts(2, 3), nextBefore: null })
    renderHome()
    fireEvent.click(await screen.findByRole('button', { name: 'Cargar más' }))
    await waitFor(() => expect(screen.getAllByTestId('post')).toHaveLength(3))
    expect(getFeedRequest).toHaveBeenLastCalledWith('c1')
  })

  it('keeps the posts when the next page fails, and "Cargar más" retries only that page (BUG-219)', async () => {
    getFeedRequest.mockResolvedValueOnce({ items: posts(0, 2), nextBefore: 'c1' })
    getFeedRequest.mockRejectedValueOnce(new Error('Sin conexión'))
    getFeedRequest.mockResolvedValueOnce({ items: posts(2, 3), nextBefore: null })
    renderHome()
    fireEvent.click(await screen.findByRole('button', { name: 'Cargar más' }))
    await waitFor(() => expect(getFeedRequest).toHaveBeenCalledTimes(2))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Cargar más' })).toBeEnabled())
    expect(screen.getAllByTestId('post')).toHaveLength(2)
    expect(screen.queryByRole('alert')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
    await waitFor(() => expect(screen.getAllByTestId('post')).toHaveLength(3))
    expect(getFeedRequest).toHaveBeenLastCalledWith('c1')
  })

  it('offers to retry when the feed fails', async () => {
    getFeedRequest.mockRejectedValueOnce(new Error('Sin conexión'))
    getFeedRequest.mockResolvedValueOnce({ items: posts(0, 1), nextBefore: null })
    renderHome()
    expect(await screen.findByRole('alert')).toHaveTextContent('Sin conexión')
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByTestId('post')).toBeTruthy()
  })

  // T127: without network, the connection notice in Spanish and «Reintentar», never the browser text
  it('without network says so in Spanish and retries without reloading', async () => {
    getFeedRequest.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    renderHome()
    expect(await screen.findByText('No se ha podido cargar el inicio')).toBeTruthy()
    expect(screen.getByText('Revisa tu conexión e inténtalo de nuevo.')).toBeTruthy()
    expect(screen.queryByText('Failed to fetch')).toBeNull()
    getFeedRequest.mockResolvedValueOnce({ items: [{ id: 'p1', body: 'Hola' }], nextBefore: null })
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('Hola')).toBeTruthy()
  })

  it('a server answer keeps its own text, with no connection notice (T127)', async () => {
    getFeedRequest.mockRejectedValueOnce(Object.assign(new Error('Acceso denegado'), { status: 403 }))
    renderHome()
    expect(await screen.findByText('Acceso denegado')).toBeTruthy()
    expect(screen.queryByText('Revisa tu conexión e inténtalo de nuevo.')).toBeNull()
  })
})
