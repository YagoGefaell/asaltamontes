import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ProfileCommunitiesSection, ProfileEventsSection, ProfilePostsSection } from './ProfileSections.jsx'
import { getMyDraftsRequest, getUserEventsRequest } from '../../features/events/services/events.service'
import { getMyCommunitiesRequest, getUserCommunitiesRequest } from '../../features/communities/services/communities.service'
import { getUserPostsRequest } from '../../features/posts/services/posts.service'

vi.mock('../../features/events/services/events.service', () => ({ getUserEventsRequest: vi.fn(), getMyDraftsRequest: vi.fn() }))
vi.mock('../../features/communities/services/communities.service', () => ({ getMyCommunitiesRequest: vi.fn(), getUserCommunitiesRequest: vi.fn() }))
vi.mock('../../features/posts/services/posts.service', () => ({ getUserPostsRequest: vi.fn() }))
vi.mock('../../features/events/components/EventCard', () => ({ default: ({ event, variant, ofOrganizer }) => <article data-variant={variant} data-of-organizer={String(Boolean(ofOrganizer))}>{event.title}</article> }))
vi.mock('../../features/posts/components/PostCard', () => ({ default: ({ post }) => <article>{post.text}</article> }))

const page = (items, hasMore = false) => ({ items, hasMore, page: 0 })
const renderIn = (ui) => render(<MemoryRouter>{ui}</MemoryRouter>)

beforeEach(() => {
  vi.clearAllMocks()
  getMyDraftsRequest.mockResolvedValue(page([]))
  getUserEventsRequest.mockResolvedValue(page([]))
})

describe('ProfileEventsSection (D-079.3)', () => {
  it('shows the number she went to and, for a friend, a link to the list', async () => {
    getUserEventsRequest.mockResolvedValue(page([{ id: 'e1', title: 'Rodaje de Bea' }]))
    renderIn(<ProfileEventsSection username="bea" isOwn={false} attendedCount={14} canViewAttended />)
    const link = screen.getByRole('link', { name: /14\s*quedadas a las que ha ido/ })
    expect(link).toHaveAttribute('href', '/users/bea/attended')
    expect(await screen.findByText('Rodaje de Bea')).toBeTruthy()
    expect(screen.getByText('Organiza')).toBeTruthy()
    expect(getUserEventsRequest).toHaveBeenCalledWith('bea', expect.objectContaining({ page: 0, size: 10 }))
    expect(getMyDraftsRequest).not.toHaveBeenCalled()
  })

  it('shows the number to anyone, but no link when she is not a friend (D-072.3)', async () => {
    renderIn(<ProfileEventsSection username="bea" isOwn={false} attendedCount={1} canViewAttended={false} />)
    expect(screen.getByText('quedada a la que ha ido')).toBeTruthy()
    await waitFor(() => expect(getUserEventsRequest).toHaveBeenCalled())
    expect(screen.queryByRole('link')).toBeNull()
  })

  it('offers «Ver todas» only when she organizes more than the preview', async () => {
    getUserEventsRequest.mockResolvedValue(page([{ id: 'a', title: 'A' }, { id: 'b', title: 'B' }, { id: 'c', title: 'C' }], true))
    renderIn(<ProfileEventsSection username="bea" isOwn={false} attendedCount={0} />)
    expect(await screen.findByRole('link', { name: 'Ver todas las que organiza' })).toHaveAttribute('href', '/users/bea/events')
  })

  it('shows what she organizes as a horizontal row of compact cards, «Ver todas» only with more than one', async () => {
    getUserEventsRequest.mockResolvedValue(page([{ id: 'a', title: 'A' }]))
    const { unmount } = renderIn(<ProfileEventsSection username="bea" isOwn={false} attendedCount={0} />)
    const row = await screen.findByRole('list', { name: 'Quedadas que organiza' })
    expect(row.querySelector('article')).toHaveAttribute('data-variant', 'compact')
    // T116 (Pf-1): her own list, so the card leaves out «Quedada de …» and the place
    expect(row.querySelector('article')).toHaveAttribute('data-of-organizer', 'true')
    expect(screen.queryByRole('link', { name: 'Ver todas las que organiza' })).toBeNull()
    unmount()
    getUserEventsRequest.mockResolvedValue(page([{ id: 'a', title: 'A' }, { id: 'b', title: 'B' }]))
    renderIn(<ProfileEventsSection username="bea" isOwn={false} attendedCount={0} />)
    expect(await screen.findByRole('link', { name: 'Ver todas las que organiza' })).toBeTruthy()
  })

  it('is not shown on someone else\'s profile when there is nothing', async () => {
    const { container } = renderIn(<ProfileEventsSection username="bea" isOwn={false} attendedCount={0} />)
    await waitFor(() => expect(container.querySelector('section')).toBeNull())
  })

  it('on her own profile: her drafts, and no «Busca una» line (it is in «Primeros pasos», PR 489)', async () => {
    getMyDraftsRequest.mockResolvedValue(page([{ id: 'd1' }, { id: 'd2' }]))
    renderIn(<ProfileEventsSection username="yo" isOwn attendedCount={0} canViewAttended />)
    expect(await screen.findByRole('link', { name: /2 borradores/ })).toHaveAttribute('href', '/me/events')
    expect(screen.queryByText('Aún no has ido a ninguna quedada.')).toBeNull()
  })

  it('on her own profile with nothing at all, the section is not shown', async () => {
    const { container } = renderIn(<ProfileEventsSection username="yo" isOwn attendedCount={0} canViewAttended />)
    await waitFor(() => expect(container.querySelector('section')).toBeNull())
  })

  it('on her own profile, before her first quedada: no «Quedadas» title, but «Organizas» if she organizes', async () => {
    getUserEventsRequest.mockResolvedValue(page([{ id: 'a', title: 'Mi rodaje' }]))
    renderIn(<ProfileEventsSection username="yo" isOwn attendedCount={0} canViewAttended />)
    expect(await screen.findByText('Mi rodaje')).toBeTruthy()
    expect(screen.queryByRole('heading', { name: 'Quedadas' })).toBeNull()
    expect(screen.getByText('Organizas')).toBeTruthy()
  })

  it('keeps the «Quedadas» title once she has been to one', () => {
    renderIn(<ProfileEventsSection username="yo" isOwn attendedCount={1} canViewAttended />)
    expect(screen.getByRole('heading', { name: 'Quedadas' })).toBeTruthy()
  })

  it('on her own profile the count opens /me/attended', () => {
    renderIn(<ProfileEventsSection username="yo" isOwn attendedCount={3} canViewAttended />)
    expect(screen.getByRole('link', { name: /3\s*quedadas a las que has ido/ })).toHaveAttribute('href', '/me/attended')
  })

  it('shows the error with a retry', async () => {
    getUserEventsRequest.mockRejectedValue(new Error('Fallo de red'))
    renderIn(<ProfileEventsSection username="bea" isOwn={false} attendedCount={2} />)
    expect(await screen.findByText('Fallo de red')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Reintentar' })).toBeTruthy()
  })
})

describe('ProfileCommunitiesSection', () => {
  const communities = (n) => Array.from({ length: n }, (_, i) => ({ id: `c${i}`, slug: `c-${i}`, name: `Comunidad ${i}` }))

  it('shows her public communities in a row, linking to each', async () => {
    getUserCommunitiesRequest.mockResolvedValue(page(communities(2)))
    renderIn(<ProfileCommunitiesSection username="bea" isOwn={false} />)
    expect(await screen.findByRole('link', { name: /Comunidad 0/ })).toHaveAttribute('href', '/communities/c-0')
    expect(screen.queryByRole('link', { name: /Ver todas/ })).toBeNull()
    expect(getMyCommunitiesRequest).not.toHaveBeenCalled()
  })

  it('offers «Ver todas» when there are more than fit', async () => {
    getUserCommunitiesRequest.mockResolvedValue(page(communities(5)))
    renderIn(<ProfileCommunitiesSection username="bea" isOwn={false} />)
    expect(await screen.findByRole('link', { name: 'Ver todas: Comunidades' })).toHaveAttribute('href', '/users/bea/communities')
  })

  it('is not shown on someone else\'s profile without communities', async () => {
    getUserCommunitiesRequest.mockResolvedValue(page([]))
    const { container } = renderIn(<ProfileCommunitiesSection username="bea" isOwn={false} />)
    await waitFor(() => expect(getUserCommunitiesRequest).toHaveBeenCalled())
    await waitFor(() => expect(container.querySelector('section')).toBeNull())
  })

  it('on her own profile, empty: one line with a link to the communities', async () => {
    getMyCommunitiesRequest.mockResolvedValue(page([]))
    renderIn(<ProfileCommunitiesSection username="yo" isOwn />)
    expect(await screen.findByRole('link', { name: 'Únete a una' })).toHaveAttribute('href', '/communities')
    expect(getUserCommunitiesRequest).not.toHaveBeenCalled()
  })
})

describe('ProfilePostsSection', () => {
  it('lists her publications', async () => {
    getUserPostsRequest.mockResolvedValue({ items: [{ id: 'p1', text: 'Niebla en el Galiñeiro' }], nextBefore: null })
    renderIn(<ProfilePostsSection username="bea" isOwn={false} />)
    expect(await screen.findByText('Niebla en el Galiñeiro')).toBeTruthy()
  })

  it('is not shown on someone else\'s profile without publications', async () => {
    getUserPostsRequest.mockResolvedValue({ items: [], nextBefore: null })
    const { container } = renderIn(<ProfilePostsSection username="bea" isOwn={false} />)
    await waitFor(() => expect(container.querySelector('section')).toBeNull())
  })

  it('on her own profile, empty: one line with a link to publish', async () => {
    getUserPostsRequest.mockResolvedValue({ items: [], nextBefore: null })
    renderIn(<ProfilePostsSection username="yo" isOwn />)
    expect(await screen.findByRole('link', { name: 'Publica algo' })).toHaveAttribute('href', '/posts/new')
  })

  it('keeps the publications when the next page fails, and "Cargar más" retries only that page (BUG-219)', async () => {
    getUserPostsRequest
      .mockResolvedValueOnce({ items: [{ id: 'p1', text: 'Primera' }], nextBefore: 'c1' })
      .mockRejectedValueOnce(new Error('Sin conexión'))
      .mockResolvedValueOnce({ items: [{ id: 'p2', text: 'Segunda' }], nextBefore: null })
    renderIn(<ProfilePostsSection username="bea" isOwn={false} />)
    fireEvent.click(await screen.findByRole('button', { name: 'Cargar más' }))
    await waitFor(() => expect(getUserPostsRequest).toHaveBeenCalledTimes(2))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Cargar más' })).toBeEnabled())
    expect(screen.getByText('Primera')).toBeTruthy()
    expect(screen.queryByRole('alert')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
    expect(await screen.findByText('Segunda')).toBeTruthy()
    expect(screen.getByText('Primera')).toBeTruthy()
    expect(getUserPostsRequest).toHaveBeenLastCalledWith('bea', 'c1')
  })

  describe('when IntersectionObserver exists (T97b)', () => {
    let observers
    beforeEach(() => {
      observers = []
      vi.stubGlobal('IntersectionObserver', class {
        constructor(callback) {
          this.callback = callback
          observers.push(this)
        }
        observe() {}
        disconnect() {}
      })
    })
    afterEach(() => vi.unstubAllGlobals())

    it('asks for the publications only when the section comes near on the scroll', async () => {
      getUserPostsRequest.mockResolvedValue({ items: [{ id: 'p1', text: 'Niebla' }], nextBefore: null })
      renderIn(<ProfilePostsSection username="bea" isOwn={false} />)
      expect(screen.getByTestId('posts-skeleton')).toBeTruthy()
      expect(getUserPostsRequest).not.toHaveBeenCalled()

      act(() => observers[0].callback([{ isIntersecting: true }]))
      expect(await screen.findByText('Niebla')).toBeTruthy()
      expect(getUserPostsRequest).toHaveBeenCalledTimes(1)
      expect(getUserPostsRequest).toHaveBeenCalledWith('bea', null)
    })

    it('does not ask while the section stays far away', () => {
      renderIn(<ProfilePostsSection username="bea" isOwn={false} />)
      act(() => observers[0].callback([{ isIntersecting: false }]))
      expect(getUserPostsRequest).not.toHaveBeenCalled()
    })
  })
})
