import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import CommunityProfileDetail from './CommunityProfileDetail.jsx'
import { useCommunityDetail } from '../../features/communities/hooks/useCommunityDetail'

vi.mock('../../features/communities/hooks/useCommunityDetail', () => ({ useCommunityDetail: vi.fn() }))
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ currentUser: { username: 'ana' } }) }))
vi.mock('../../features/search/hooks/useSearchSection', () => ({
  useSearchSection: () => ({ items: [], loading: false, error: null, hasMore: false }),
}))
vi.mock('../../features/events/services/events.service', () => ({ getCommunityEventsRequest: vi.fn() }))
vi.mock('../../features/communities/services/communities.service', () => ({
  joinCommunityRequest: vi.fn(), leaveCommunityRequest: vi.fn(),
}))
vi.mock('../../features/reports/components/ReportMenu', () => ({ default: () => null }))
vi.mock('./CommunityProfileTabs', () => ({
  CommunityPostsTab: () => null, CommunityEventsTab: () => null, CommunityMembersTab: () => null,
}))

const open = (role, extra = {}) => {
  useCommunityDetail.mockReturnValue({
    community: { id: 'c1', slug: 'cabras', name: 'Cabras', role, memberCount: 3, ...extra },
    setCommunity: vi.fn(), loading: false, error: null,
  })
  render(
    <MemoryRouter initialEntries={['/communities/cabras']}>
      <Routes><Route path="/communities/:slug" element={<CommunityProfileDetail />} /></Routes>
    </MemoryRouter>,
  )
}

describe('CommunityProfileDetail actions', () => {
  it('the owner sees a label next to the name, with no disabled-looking button nor a chat button (T65c)', () => {
    open('OWNER')
    expect(screen.getByText('Eres la propietaria')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /propietaria/i })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Chat' })).toBeNull()
    expect(screen.getByRole('button', { name: 'Ir a ajustes de comunidad' })).toBeInTheDocument()
  })

  it('a plain member has no settings button', () => {
    open('MEMBER')
    expect(screen.queryByRole('button', { name: 'Ir a ajustes de comunidad' })).toBeNull()
  })

  it('a plain member still in the archived chat gets the settings button, to read it (T65c)', () => {
    open('MEMBER', { archivedChat: true })
    expect(screen.getByRole('button', { name: 'Ir a ajustes de comunidad' })).toBeInTheDocument()
  })

  it('the old slug of a merged community lands on the one it went into (T66)', () => {
    // The API answers the old slug with a 301 that fetch follows: the detail is the kept community's
    useCommunityDetail.mockReturnValue({
      community: { id: 'c2', slug: 'asaltamontes-vigo', name: 'Asaltamontes Vigo', role: 'MEMBER', memberCount: 9 },
      setCommunity: vi.fn(), loading: false, error: null,
    })
    render(
      <MemoryRouter initialEntries={['/communities/vigo-viejo']}>
        <Routes>
          <Route path="/communities/:slug" element={<CommunityProfileDetail />} />
        </Routes>
      </MemoryRouter>,
    )
    expect(useCommunityDetail).toHaveBeenLastCalledWith('asaltamontes-vigo')
  })

  it('a member keeps the leave button and no label', () => {
    open('MEMBER')
    expect(screen.queryByText('Eres la propietaria')).toBeNull()
    expect(screen.getByRole('button', { name: 'Salir de la comunidad' })).toBeInTheDocument()
  })
})
