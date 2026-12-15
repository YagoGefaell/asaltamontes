import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ProfileEventsPage from './ProfileEventsPage.jsx'
import ProfileCommunitiesPage from './ProfileCommunitiesPage.jsx'
import { getMyDraftsRequest, getUserEventsRequest } from '../../features/events/services/events.service'
import { getMyCommunitiesRequest, getUserCommunitiesRequest } from '../../features/communities/services/communities.service'

vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ currentUser: { username: 'yo' } }) }))
vi.mock('../../features/users/hooks/useUserProfile', () => ({ useUserProfile: () => ({ userProfile: null }) }))
vi.mock('../../features/events/services/events.service', () => ({ getUserEventsRequest: vi.fn(), getMyDraftsRequest: vi.fn() }))
vi.mock('../../features/communities/services/communities.service', () => ({ getMyCommunitiesRequest: vi.fn(), getUserCommunitiesRequest: vi.fn() }))
vi.mock('../../features/events/components/EventCard', () => ({
  default: ({ event, draft }) => <article>{event.title}{draft ? ' (borrador)' : ''}</article>,
}))
vi.mock('../../features/search/components/CommunityRow', () => ({ default: ({ community }) => <div>{community.name}</div> }))

const page = (items, hasMore = false) => ({ items, hasMore, page: 0 })

const renderAt = (path) =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/me/events" element={<ProfileEventsPage />} />
        <Route path="/users/:username/events" element={<ProfileEventsPage />} />
        <Route path="/me/communities" element={<ProfileCommunitiesPage />} />
        <Route path="/users/:username/communities" element={<ProfileCommunitiesPage />} />
      </Routes>
    </MemoryRouter>,
  )

beforeEach(() => {
  vi.clearAllMocks()
  getMyDraftsRequest.mockResolvedValue(page([]))
})

describe('ProfileEventsPage («Ver todas» of Quedadas)', () => {
  it('lists her own: drafts first, then what she organizes', async () => {
    getMyDraftsRequest.mockResolvedValue(page([{ id: 'd', title: 'Escaleras' }]))
    getUserEventsRequest.mockResolvedValue(page([{ id: 'a', title: 'Rodaje del martes' }]))
    renderAt('/me/events')
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Quedadas que organizas')
    expect(await screen.findByText('Escaleras (borrador)')).toBeTruthy()
    expect(await screen.findByText('Rodaje del martes')).toBeTruthy()
    expect(getUserEventsRequest).toHaveBeenCalledWith('yo', expect.objectContaining({ page: 0 }))
  })

  it('lists someone else\'s, never her drafts, and loads more', async () => {
    getUserEventsRequest
      .mockResolvedValueOnce(page([{ id: 'a', title: 'Primera' }], true))
      .mockResolvedValueOnce(page([{ id: 'b', title: 'Segunda' }]))
    renderAt('/users/bea/events')
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Quedadas que organiza')
    expect(await screen.findByText('Primera')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: /Cargar más/ }))
    expect(await screen.findByText('Segunda')).toBeTruthy()
    expect(getUserEventsRequest).toHaveBeenLastCalledWith('bea', expect.objectContaining({ page: 1 }))
    expect(getMyDraftsRequest).not.toHaveBeenCalled()
  })

  it('empty: a link to organize on her own, only the line on someone else\'s', async () => {
    getUserEventsRequest.mockResolvedValue(page([]))
    renderAt('/me/events')
    expect(await screen.findByRole('link', { name: 'Organiza una' })).toHaveAttribute('href', '/events/new')
  })

  it('empty on someone else\'s: only the line', async () => {
    getUserEventsRequest.mockResolvedValue(page([]))
    renderAt('/users/bea/events')
    expect(await screen.findByText('No hay quedadas a la vista.')).toBeTruthy()
    expect(screen.queryByRole('link')).toBeNull()
  })
})

describe('ProfileCommunitiesPage («Ver todas» of Comunidades)', () => {
  it('lists her own communities', async () => {
    getMyCommunitiesRequest.mockResolvedValue(page([{ id: 'c1', name: 'Cabras' }]))
    renderAt('/me/communities')
    expect(await screen.findByText('Cabras')).toBeTruthy()
    expect(getUserCommunitiesRequest).not.toHaveBeenCalled()
  })

  it('lists someone else\'s public communities and loads more', async () => {
    getUserCommunitiesRequest
      .mockResolvedValueOnce(page([{ id: 'c1', name: 'Valkirias' }], true))
      .mockResolvedValueOnce(page([{ id: 'c2', name: 'Trail Galiñeiro' }]))
    renderAt('/users/bea/communities')
    expect(await screen.findByText('Valkirias')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: /Cargar más/ }))
    expect(await screen.findByText('Trail Galiñeiro')).toBeTruthy()
  })

  it('empty: a link on her own, only the line on someone else\'s', async () => {
    getMyCommunitiesRequest.mockResolvedValue(page([]))
    renderAt('/me/communities')
    expect(await screen.findByRole('link', { name: 'Únete a una' })).toHaveAttribute('href', '/communities')
  })

  it('empty on someone else\'s: only the line', async () => {
    getUserCommunitiesRequest.mockResolvedValue(page([]))
    renderAt('/users/bea/communities')
    expect(await screen.findByText('Sin comunidades públicas.')).toBeTruthy()
    expect(screen.queryByRole('link')).toBeNull()
  })
})
