import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import CommunityMembers, { CommunityMembersList } from './CommunityMembers.jsx'
import { getCommunityMembersPageRequest } from '../../features/communities/services/communities.service'
import { useCommunityDetail } from '../../features/communities/hooks/useCommunityDetail'

vi.mock('../../features/communities/services/communities.service', () => ({ getCommunityMembersPageRequest: vi.fn() }))
vi.mock('../../features/communities/hooks/useCommunityDetail', () => ({ useCommunityDetail: vi.fn() }))
vi.mock('../../shared/ui/UserCard', () => ({
  default: ({ username }) => <div data-testid="user-card">{username}</div>,
}))

const renderIn = (ui) => render(<MemoryRouter>{ui}</MemoryRouter>)
const community = { id: 'c1', slug: 'cabras', name: 'Cabras', role: 'MEMBER', memberCount: 3 }

beforeEach(() => vi.clearAllMocks())

describe('CommunityMembers (T65b)', () => {
  it('is a screen of its own with a back arrow, for the community of the URL', async () => {
    useCommunityDetail.mockReturnValue({ community, loading: false, error: null })
    getCommunityMembersPageRequest.mockResolvedValue({ items: [{ username: 'ana' }], hasMore: false })
    render(
      <MemoryRouter initialEntries={['/communities/cabras/members']}>
        <Routes><Route path="/communities/:slug/members" element={<CommunityMembers />} /></Routes>
      </MemoryRouter>,
    )
    expect(screen.getByRole('heading', { name: 'Miembros' })).toBeInTheDocument()
    expect(useCommunityDetail).toHaveBeenCalledWith('cabras')
    expect(await screen.findByText('ana')).toBeInTheDocument()
  })

  it('an unknown community says so', () => {
    useCommunityDetail.mockReturnValue({ community: null, loading: false, error: 'Comunidad no encontrada' })
    render(
      <MemoryRouter initialEntries={['/communities/nada/members']}>
        <Routes><Route path="/communities/:slug/members" element={<CommunityMembers />} /></Routes>
      </MemoryRouter>,
    )
    expect(screen.getByText('Comunidad no encontrada')).toBeInTheDocument()
  })
})

describe('CommunityMembersList', () => {
  it('does not ask for the list to someone who is not a member', () => {
    renderIn(<CommunityMembersList community={{ ...community, role: null }} />)
    expect(screen.getByText('Solo las miembros ven la lista.')).toBeInTheDocument()
    expect(getCommunityMembersPageRequest).not.toHaveBeenCalled()
  })

  it('lists the members as rows without a search field up to 20', async () => {
    getCommunityMembersPageRequest.mockResolvedValue({ items: [{ username: 'ana' }, { username: 'bea' }], hasMore: false })
    renderIn(<CommunityMembersList community={community} />)
    expect(await screen.findAllByTestId('user-card')).toHaveLength(2)
    expect(screen.queryByRole('search')).not.toBeInTheDocument()
  })

  it('offers a search field above 20 members and filters the list', async () => {
    getCommunityMembersPageRequest.mockResolvedValue({ items: [{ username: 'ana' }, { username: 'bea' }], hasMore: false })
    renderIn(<CommunityMembersList community={{ ...community, memberCount: 21 }} />)
    await screen.findAllByTestId('user-card')
    fireEvent.change(screen.getByLabelText('Buscar miembros'), { target: { value: '@be' } })
    expect(screen.getAllByTestId('user-card')).toHaveLength(1)
    fireEvent.change(screen.getByLabelText('Buscar miembros'), { target: { value: 'zzz' } })
    expect(screen.getByText('Ninguna miembro coincide con la búsqueda.')).toBeInTheDocument()
  })

  it('loads the next page on demand', async () => {
    getCommunityMembersPageRequest
      .mockResolvedValueOnce({ items: [{ username: 'ana' }], hasMore: true })
      .mockResolvedValueOnce({ items: [{ username: 'bea' }], hasMore: false })
    renderIn(<CommunityMembersList community={community} />)
    fireEvent.click(await screen.findByRole('button', { name: 'Cargar más' }))
    expect(await screen.findByText('bea')).toBeInTheDocument()
    expect(getCommunityMembersPageRequest).toHaveBeenLastCalledWith('c1', 1)
  })
})
