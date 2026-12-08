import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ProfileCommunities, ProfileEvents } from './ProfileTabs.jsx'
import { getEventsRequest, getMyDraftsRequest, getUserEventsRequest } from '../../features/events/services/events.service'
import { getMyCommunitiesRequest, getUserCommunitiesRequest } from '../../features/communities/services/communities.service'

vi.mock('../../features/events/services/events.service', () => ({ getEventsRequest: vi.fn(), getUserEventsRequest: vi.fn(), getMyDraftsRequest: vi.fn() }))
vi.mock('../../features/communities/services/communities.service', () => ({ getMyCommunitiesRequest: vi.fn(), getUserCommunitiesRequest: vi.fn() }))
vi.mock('../../features/events/components/EventCard', () => ({
  default: ({ event, draft }) => <div data-testid="event-card">{event.title}{draft ? ' (borrador)' : ''}</div>,
}))
vi.mock('../../features/search/components/CommunityRow', () => ({
  default: ({ community }) => <div data-testid="community-row">{community.name}</div>,
}))

const page = (items) => ({ items, hasMore: false, page: 0 })
const renderIn = (ui) => render(<MemoryRouter>{ui}</MemoryRouter>)

beforeEach(() => {
  vi.clearAllMocks()
  getMyDraftsRequest.mockResolvedValue(page([]))
})

describe('ProfileEvents', () => {
  it('shows her drafts first, labelled, only on her own profile (T57c)', async () => {
    getMyDraftsRequest.mockResolvedValue(page([{ id: 'd', title: 'Escaleras' }]))
    getEventsRequest.mockResolvedValue(page([{ id: 'a', title: 'Trail del Montseny' }]))
    renderIn(<ProfileEvents />)
    expect(await screen.findByText('Escaleras (borrador)')).toBeTruthy()
    expect(await screen.findByText('Trail del Montseny')).toBeTruthy()
  })

  it('never asks for drafts on someone else\'s profile', async () => {
    getUserEventsRequest.mockResolvedValue(page([]))
    renderIn(<ProfileEvents username="bea" />)
    await screen.findByText('No hay quedadas a la vista.')
    expect(getMyDraftsRequest).not.toHaveBeenCalled()
  })

  it('asks for her upcoming events and lists them', async () => {
    getEventsRequest.mockResolvedValue(page([{ id: 'a', title: 'Trail del Montseny' }]))
    renderIn(<ProfileEvents />)
    expect(await screen.findByText('Trail del Montseny')).toBeTruthy()
    expect(getEventsRequest).toHaveBeenCalledWith(expect.objectContaining({ mine: true, page: 0 }))
  })

  it('empty, one line with a link to the events (T86b)', async () => {
    getEventsRequest.mockResolvedValue(page([]))
    renderIn(<ProfileEvents />)
    expect(await screen.findByText(/Aún no tienes quedadas\./)).toHaveTextContent('Aún no tienes quedadas. Busca una')
    expect(screen.getByRole('link', { name: 'Busca una' })).toHaveAttribute('href', '/events')
    expect(screen.queryByRole('button')).toBeNull()
  })

  it('shows the error with a retry', async () => {
    getEventsRequest.mockRejectedValue(new Error('Fallo de red'))
    renderIn(<ProfileEvents />)
    expect(await screen.findByText('Fallo de red')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Reintentar' })).toBeTruthy()
  })
})

describe('ProfileCommunities', () => {
  it('lists her communities', async () => {
    getMyCommunitiesRequest.mockResolvedValue(page([{ id: 'c1', name: 'Cabras' }]))
    renderIn(<ProfileCommunities />)
    expect(await screen.findByText('Cabras')).toBeTruthy()
  })

  it('empty, one line with a link to the communities (T86b)', async () => {
    getMyCommunitiesRequest.mockResolvedValue(page([]))
    renderIn(<ProfileCommunities />)
    expect(await screen.findByText(/Aún no estás en ninguna comunidad\./)).toHaveTextContent('Aún no estás en ninguna comunidad. Únete a una')
    expect(screen.getByRole('link', { name: 'Únete a una' })).toHaveAttribute('href', '/communities')
  })
})

describe('Someone else\'s profile tabs', () => {
  it('lists the events she organizes through her own endpoint, not mine', async () => {
    getUserEventsRequest.mockResolvedValue(page([{ id: 'a', title: 'Rodada de Bea' }]))
    renderIn(<ProfileEvents username="bea" />)
    expect(await screen.findByText('Rodada de Bea')).toBeTruthy()
    expect(getUserEventsRequest).toHaveBeenCalledWith('bea', expect.objectContaining({ page: 0 }))
    expect(getEventsRequest).not.toHaveBeenCalled()
  })

  it('empty, only the line: there is nothing to do on someone else\'s profile (T86b)', async () => {
    getUserEventsRequest.mockResolvedValue(page([]))
    getUserCommunitiesRequest.mockResolvedValue(page([]))
    renderIn(<><ProfileEvents username="bea" /><ProfileCommunities username="bea" /></>)
    expect(await screen.findByText('No hay quedadas a la vista.')).toBeTruthy()
    expect(await screen.findByText('Sin comunidades públicas.')).toBeTruthy()
    expect(screen.queryByRole('link')).toBeNull()
  })

  it('lists her public communities', async () => {
    getUserCommunitiesRequest.mockResolvedValue(page([{ id: 'c', name: 'Valkirias' }]))
    renderIn(<ProfileCommunities username="bea" />)
    expect(await screen.findByText('Valkirias')).toBeTruthy()
    expect(getMyCommunitiesRequest).not.toHaveBeenCalled()
  })
})
