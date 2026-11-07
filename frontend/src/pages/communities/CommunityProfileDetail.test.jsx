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
vi.mock('../../features/communities/components/CommunityChatButton', () => ({ default: () => <button>Chat</button> }))
vi.mock('../../features/reports/components/ReportMenu', () => ({ default: () => null }))
vi.mock('./CommunityProfileTabs', () => ({
  CommunityPostsTab: () => null, CommunityEventsTab: () => null, CommunityMembersTab: () => null,
}))

const open = (role) => {
  useCommunityDetail.mockReturnValue({
    community: { id: 'c1', slug: 'cabras', name: 'Cabras', role, memberCount: 3 },
    setCommunity: vi.fn(), loading: false, error: null,
  })
  render(
    <MemoryRouter initialEntries={['/communities/cabras']}>
      <Routes><Route path="/communities/:slug" element={<CommunityProfileDetail />} /></Routes>
    </MemoryRouter>,
  )
}

describe('CommunityProfileDetail actions', () => {
  it('the owner sees a label next to the name and Chat alone, with no disabled-looking button', () => {
    open('OWNER')
    expect(screen.getByText('Eres la propietaria')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /propietaria/i })).toBeNull()
    expect(screen.getByRole('button', { name: 'Chat' })).toBeInTheDocument()
  })

  it('a member keeps the leave button and no label', () => {
    open('MEMBER')
    expect(screen.queryByText('Eres la propietaria')).toBeNull()
    expect(screen.getByRole('button', { name: 'Salir de la comunidad' })).toBeInTheDocument()
  })
})
