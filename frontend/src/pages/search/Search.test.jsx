import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { QueryClientProvider } from '@tanstack/react-query'
import { createQueryClient } from '../../lib/query/queryClient.js'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../features/users/services/users.service', () => ({ getAllUsersRequest: vi.fn() }))
vi.mock('../../features/communities/services/communities.service', () => ({ getCommunitiesRequest: vi.fn() }))
vi.mock('../../features/events/services/events.service', () => ({ getEventsRequest: vi.fn() }))
vi.mock('../../features/posts/services/posts.service', () => ({ getExplorePostsRequest: vi.fn() }))
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ currentUser: { username: 'yo' } }) }))
vi.mock('../../shared/ui/UserCard', () => ({
  default: ({ username }) => <div data-testid="user-row"><a href={`/${username}`}>@{username}</a></div>,
}))
vi.mock('../../features/search/components/CommunityRow', () => ({
  default: ({ community }) => <div data-testid="community-row">{community.name}</div>,
}))
vi.mock('../../features/events/components/EventCard', () => ({
  default: ({ event }) => <div data-testid="event-row">{event.title}</div>,
}))

import Search from './Search.jsx'
import { getAllUsersRequest } from '../../features/users/services/users.service'
import { getCommunitiesRequest } from '../../features/communities/services/communities.service'
import { getEventsRequest } from '../../features/events/services/events.service'
import { getExplorePostsRequest } from '../../features/posts/services/posts.service'
import { recentKey } from '../../features/search/hooks/useRecentSearches.js'
import i18n from '../../i18n/index.js'

const RECENT_KEY = recentKey('yo')

const users = (n) => ({ content: Array.from({ length: n }, (_, i) => ({ username: `ana${i}` })), last: true })
const communities = (n) => ({ items: Array.from({ length: n }, (_, i) => ({ id: `c${i}`, name: `Club ${i}` })), hasMore: false, page: 0 })
const events = (n) => ({ items: Array.from({ length: n }, (_, i) => ({ id: `e${i}`, title: `Quedada ${i}` })), hasMore: false, page: 0 })

function renderAt(url = '/search') {
  return render(<QueryClientProvider client={createQueryClient()}><MemoryRouter initialEntries={[url]}><Search /></MemoryRouter></QueryClientProvider>)
}

const settle = () => act(async () => { await new Promise((r) => setTimeout(r, 350)) })

describe('Search (T29d)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    window.localStorage.clear()
    getAllUsersRequest.mockResolvedValue(users(5))
    getCommunitiesRequest.mockResolvedValue(communities(5))
    getEventsRequest.mockResolvedValue(events(5))
    getExplorePostsRequest.mockResolvedValue({ items: [], nextBefore: null })
  })

  it('without text asks only for the explore grid, not for people, communities or events', async () => {
    renderAt()
    await settle()
    expect(getExplorePostsRequest).toHaveBeenCalled()
    expect(getAllUsersRequest).not.toHaveBeenCalled()
    expect(getCommunitiesRequest).not.toHaveBeenCalled()
    expect(getEventsRequest).not.toHaveBeenCalled()
    expect(screen.queryByRole('region')).not.toBeInTheDocument()
  })

  it('without text shows a 3-column grid of thumbnails that open the publication', async () => {
    getExplorePostsRequest.mockResolvedValue({
      items: [
        { id: 'p1', author: { username: 'ana', fullName: 'Ana Gil' }, media: [{ thumb: '/t1.webp' }] },
        { id: 'p2', author: { username: 'bea' }, media: [{ thumb: '/t2.webp' }] },
      ],
      nextBefore: null,
    })
    renderAt()
    const link = await screen.findByRole('link', { name: 'Publicación de Ana Gil' })
    expect(link).toHaveAttribute('href', '/search/explore/p1')
    expect(link.querySelector('img')).toHaveAttribute('src', '/t1.webp')
    expect(screen.getByRole('link', { name: 'Publicación de bea' })).toBeInTheDocument()
  })

  it('hides the grid once she searches', async () => {
    getExplorePostsRequest.mockResolvedValue({ items: [{ id: 'p1', author: { username: 'ana' }, media: [{ thumb: '/t.webp' }] }], nextBefore: null })
    renderAt('/search?q=ana')
    await settle()
    expect(screen.queryByRole('list', { name: 'Publicaciones para descubrir' })).not.toBeInTheDocument()
  })

  it('speaks English when the interface is in English (T131)', async () => {
    i18n.changeLanguage('en')
    getAllUsersRequest.mockResolvedValue(users(0))
    getCommunitiesRequest.mockResolvedValue(communities(0))
    getEventsRequest.mockResolvedValue(events(0))
    renderAt('/search?q=zzz')
    expect(await screen.findByText('No results for «zzz»')).toBeInTheDocument()
    expect(screen.getAllByRole('tab').map((t) => t.textContent)).toEqual(['All', 'People', 'Communities', 'Events'])
    expect(screen.getAllByRole('button', { name: 'Clear search' })).toHaveLength(2)
  })

  it('titles each kind of result in "Todo"', async () => {
    renderAt('/search?q=ana')
    expect(await screen.findByRole('heading', { name: 'Personas' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Comunidades' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Quedadas' })).toBeInTheDocument()
  })

  it('without posts to discover, offers a link to the events instead of a dead end (T115)', async () => {
    renderAt()
    expect(await screen.findByText(/Aún no hay nada que descubrir/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Mira las quedadas de tu zona' })).toHaveAttribute('href', '/events')
  })

  it('starts blank and shows the four tabs as soon as she taps the field, before she types', () => {
    renderAt()
    expect(screen.queryByRole('tab')).not.toBeInTheDocument()
    fireEvent.focus(screen.getByRole('searchbox'))
    expect(screen.getAllByRole('tab').map((t) => t.textContent)).toEqual(['Todo', 'Personas', 'Comunidades', 'Quedadas'])
    fireEvent.click(screen.getByRole('tab', { name: 'Personas' }))
    expect(screen.getByRole('tab', { name: 'Personas' })).toHaveAttribute('aria-selected', 'true')
    expect(getAllUsersRequest).not.toHaveBeenCalled()
  })

  it('"Todo" shows a few of each kind with "Ver todas", which opens the tab', async () => {
    renderAt('/search?q=ana')
    await waitFor(() => expect(screen.getAllByTestId('user-row')).toHaveLength(3))
    expect(screen.getAllByTestId('community-row')).toHaveLength(3)
    expect(screen.getAllByTestId('event-row')).toHaveLength(3)
    fireEvent.click(screen.getAllByRole('button', { name: 'Ver todas' })[0])
    expect(screen.getByRole('tab', { name: 'Personas' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getAllByTestId('user-row')).toHaveLength(5)
    expect(screen.queryByTestId('community-row')).not.toBeInTheDocument()
  })

  it('opens the tab given in the URL and searches only that kind', async () => {
    renderAt('/search?tab=communities&q=trail')
    await waitFor(() => expect(screen.getAllByTestId('community-row')).toHaveLength(5))
    expect(screen.getByRole('tab', { name: 'Comunidades' })).toHaveAttribute('aria-selected', 'true')
    // The tab already says what they are: no repeated "Comunidades" title
    expect(screen.queryByRole('heading', { name: 'Comunidades' })).not.toBeInTheDocument()
    expect(getAllUsersRequest).not.toHaveBeenCalled()
    expect(getEventsRequest).not.toHaveBeenCalled()
    expect(getCommunitiesRequest).toHaveBeenCalledWith(expect.objectContaining({ query: 'trail' }))
  })

  it('searches events by text (title, city or place) with q', async () => {
    renderAt('/search?tab=events&q=Madrid')
    await waitFor(() => expect(getEventsRequest).toHaveBeenCalledWith(expect.objectContaining({ q: 'Madrid' })))
  })

  it('searches after she stops typing and remembers the term on submit', async () => {
    renderAt()
    const input = screen.getByRole('searchbox', { name: 'Buscar' })
    fireEvent.change(input, { target: { value: 'laura' } })
    await settle()
    expect(getAllUsersRequest).toHaveBeenCalledWith(0, 20, 'laura')
    fireEvent.submit(input.closest('form'))
    expect(JSON.parse(window.localStorage.getItem(RECENT_KEY))).toEqual(['laura'])
  })

  it('hides recents until she focuses the field, and then shows them under the tabs', () => {
    window.localStorage.setItem(RECENT_KEY, JSON.stringify(['marta']))
    renderAt()
    expect(screen.queryByText('Recientes')).not.toBeInTheDocument()
    fireEvent.focus(screen.getByRole('searchbox'))
    expect(screen.getByText('Recientes')).toBeInTheDocument()
    expect(screen.getAllByRole('tab')).toHaveLength(4)
  })

  it('"Cancelar" clears the text and leaves search mode', async () => {
    window.localStorage.setItem(RECENT_KEY, JSON.stringify(['marta']))
    renderAt('/search?q=ana')
    const input = screen.getByRole('searchbox')
    fireEvent.focus(input)
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
    expect(input).toHaveValue('')
    expect(screen.queryByText('Recientes')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Cancelar' })).not.toBeInTheDocument()
    await settle()
    expect(screen.queryByRole('region')).not.toBeInTheDocument()
  })

  it('says there are no recents when she focuses the field without history', () => {
    renderAt()
    fireEvent.focus(screen.getByRole('searchbox'))
    expect(screen.getByText('No hay búsquedas recientes.')).toBeInTheDocument()
  })

  it('lists recents on focus, reuses one and removes another', async () => {
    window.localStorage.setItem(RECENT_KEY, JSON.stringify(['marta', 'laura']))
    renderAt()
    fireEvent.focus(screen.getByRole('searchbox'))
    expect(screen.getByText('Recientes')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Quitar laura de recientes' }))
    expect(screen.queryByText('laura')).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'marta' }))
    expect(screen.getByRole('searchbox')).toHaveValue('marta')
    await waitFor(() => expect(getAllUsersRequest).toHaveBeenCalledWith(0, 20, 'marta'))
  })

  it('does not break when localStorage is unavailable', () => {
    const spy = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('blocked') })
    renderAt()
    expect(screen.getByRole('searchbox')).toBeInTheDocument()
    spy.mockRestore()
  })

  it('shows an empty state when nothing matches', async () => {
    getAllUsersRequest.mockResolvedValue(users(0))
    getCommunitiesRequest.mockResolvedValue(communities(0))
    getEventsRequest.mockResolvedValue(events(0))
    renderAt('/search?q=zzz')
    expect(await screen.findByText('No hay resultados para «zzz»')).toBeInTheDocument()
  })

  it('"Borrar búsqueda" does not keep the term in her recents (BUG-230)', async () => {
    getAllUsersRequest.mockResolvedValue(users(0))
    getCommunitiesRequest.mockResolvedValue(communities(0))
    getEventsRequest.mockResolvedValue(events(0))
    renderAt('/search?q=xyzq')
    fireEvent.click(await screen.findByRole('button', { name: 'Borrar búsqueda' }))
    expect(window.localStorage.getItem(RECENT_KEY)).toBeNull()
  })

  it('opening a result keeps the term in her recents, "Ver todas" does not (BUG-230)', async () => {
    renderAt('/search?q=ana')
    await waitFor(() => expect(screen.getAllByTestId('user-row').length).toBeGreaterThan(0))
    fireEvent.click(screen.getAllByRole('button', { name: 'Ver todas' })[0])
    expect(window.localStorage.getItem(RECENT_KEY)).toBeNull()
    fireEvent.click(screen.getByRole('link', { name: '@ana0' }))
    expect(JSON.parse(window.localStorage.getItem(RECENT_KEY))).toEqual(['ana'])
  })

  it('shows skeletons while loading', () => {
    getAllUsersRequest.mockReturnValue(new Promise(() => {}))
    renderAt('/search?tab=users&q=ana')
    expect(screen.getAllByTestId('search-skeleton').length).toBeGreaterThan(0)
  })

  it('shows an error with "Reintentar" that asks again', async () => {
    getAllUsersRequest.mockRejectedValueOnce(new Error('Error obteniendo usuarios'))
    renderAt('/search?tab=users&q=ana')
    expect(await screen.findByRole('alert')).toHaveTextContent('Error obteniendo usuarios')
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    await waitFor(() => expect(screen.getAllByTestId('user-row')).toHaveLength(5))
  })
  it('with one character searches people and communities but not events, and shows no error (BUG-228)', async () => {
    renderAt()
    fireEvent.change(screen.getByRole('searchbox', { name: 'Buscar' }), { target: { value: 'a' } })
    await settle()
    expect(getAllUsersRequest).toHaveBeenCalledWith(0, 20, 'a')
    expect(getCommunitiesRequest).toHaveBeenCalledWith(expect.objectContaining({ query: 'a' }))
    expect(getEventsRequest).not.toHaveBeenCalled()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Quedadas' })).not.toBeInTheDocument()
  })

  it('in the events tab with one character asks for one more letter instead of searching (BUG-228)', async () => {
    renderAt('/search?tab=events&q=a')
    await settle()
    expect(getEventsRequest).not.toHaveBeenCalled()
    expect(screen.getByText('Escribe al menos 2 letras.')).toBeInTheDocument()
    expect(screen.queryByText(/No hay resultados/)).not.toBeInTheDocument()
  })

  it('caps the text field at 80 characters (BUG-228)', async () => {
    expect(renderAt().container.querySelector('input')).toHaveAttribute('maxlength', '80')
  })

  it('cuts a longer term from the URL to 80 characters for events (BUG-228)', async () => {
    renderAt(`/search?tab=events&q=${'b'.repeat(100)}`)
    await waitFor(() => expect(getEventsRequest).toHaveBeenCalledWith(expect.objectContaining({ q: 'b'.repeat(80) })))
  })
})
