import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import CommunityFeed from './CommunityFeed.jsx'
import { getCommunityPostsRequest } from '../../features/posts/services/posts.service'
import { getCommunityPastEventsRequest } from '../../features/events/services/events.service'

vi.mock('../../features/posts/services/posts.service', () => ({ getCommunityPostsRequest: vi.fn() }))
vi.mock('../../features/events/services/events.service', () => ({ getCommunityPastEventsRequest: vi.fn() }))
vi.mock('../../features/events/components/EventCard', () => ({
  default: ({ event }) => <div data-testid="item">Quedada {event.title}</div>,
}))
vi.mock('../../features/posts/components/PostCard', () => ({
  default: ({ post }) => <div data-testid="item">Publicación {post.body}</div>,
}))

const community = { id: 'c1', slug: 'cabras', name: 'Cabras', role: 'MEMBER', visibility: 'PUBLIC' }
const section = (over = {}) => ({
  items: [], loading: false, loadingMore: false, hasMore: false, error: null, loadMore: vi.fn(), retry: vi.fn(), ...over,
})
const renderFeed = (props) => render(<MemoryRouter><CommunityFeed community={community} eventsSection={section()} {...props} /></MemoryRouter>)
const texts = () => screen.getAllByTestId('item').map((el) => el.textContent)

beforeEach(() => {
  vi.clearAllMocks()
  getCommunityPostsRequest.mockResolvedValue({ items: [], nextBefore: null })
  getCommunityPastEventsRequest.mockResolvedValue({ items: [], hasMore: false })
})

describe('CommunityFeed (T65b)', () => {
  it('one list: the upcoming events by date (but the next one, already above), then the wall newest first', async () => {
    getCommunityPostsRequest.mockResolvedValue({
      items: [{ id: 'p1', body: 'Aviso', createdAt: '2026-11-20T10:00:00Z' }], nextBefore: null,
    })
    getCommunityPastEventsRequest.mockResolvedValue({
      items: [{ id: 'e0', title: 'Pasada', startsAt: '2026-11-25T08:00:00Z' }], hasMore: false,
    })
    renderFeed({ eventsSection: section({ items: [{ id: 'e1', title: 'Próxima' }, { id: 'e2', title: 'Después' }] }) })

    expect(await screen.findByText('Publicación Aviso')).toBeInTheDocument()
    expect(texts()).toEqual(['Quedada Después', 'Quedada Pasada', 'Publicación Aviso'])
    expect(screen.queryByRole('tab')).toBeNull()
    expect(getCommunityPostsRequest).toHaveBeenCalledWith('cabras', null)
    expect(getCommunityPastEventsRequest).toHaveBeenCalledWith('cabras', { page: 0 })
  })

  it('while there are more upcoming events the end of the list brings them, and the wall waits', () => {
    const s = section({ items: [{ id: 'e1', title: 'Próxima' }, { id: 'e2', title: 'Después' }], hasMore: true })
    renderFeed({ eventsSection: s })
    fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
    expect(s.loadMore).toHaveBeenCalled()
    expect(getCommunityPostsRequest).not.toHaveBeenCalled()
  })

  it('an empty wall says nothing to a member and invites a captain to publish (T86b)', async () => {
    const { unmount } = renderFeed()
    await vi.waitFor(() => expect(getCommunityPostsRequest).toHaveBeenCalled())
    expect(screen.queryByText(/Aún no hay publicaciones/)).toBeNull()
    unmount()

    renderFeed({ community: { ...community, role: 'MODERATOR' } })
    expect(await screen.findByRole('link', { name: 'Publica la primera' })).toHaveAttribute('href', '/posts/new')
    expect(screen.queryByRole('button', { name: 'Publicar' })).toBeNull()
  })

  it('someone outside a private community gets no wall', () => {
    renderFeed({ community: { ...community, visibility: 'PRIVATE', role: null } })
    expect(getCommunityPostsRequest).not.toHaveBeenCalled()
  })

  it('a failed wall shows the error and retries', async () => {
    getCommunityPostsRequest.mockRejectedValueOnce(new Error('Sin conexión'))
    renderFeed()
    fireEvent.click(await screen.findByRole('button', { name: 'Reintentar' }))
    await vi.waitFor(() => expect(getCommunityPostsRequest).toHaveBeenCalledTimes(2))
    await vi.waitFor(() => expect(screen.queryByRole('alert')).toBeNull())
  })
})
