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

  it('without network loading the community, the connection notice retries it (T127)', () => {
    const refetch = vi.fn()
    useCommunityDetail.mockReturnValue({ community: null, loading: false, error: 'No internet connection', offline: true, refetch })
    render(
      <MemoryRouter initialEntries={['/communities/cabras/members']}>
        <Routes><Route path="/communities/:slug/members" element={<CommunityMembers />} /></Routes>
      </MemoryRouter>,
    )
    expect(screen.getByText('No se ha podido cargar la lista de miembros')).toBeInTheDocument()
    expect(screen.queryByText('No internet connection')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(refetch).toHaveBeenCalled()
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

describe('CommunityMembersList without network (T127)', () => {
  it('shows the connection notice and retries the list', async () => {
    getCommunityMembersPageRequest
      .mockRejectedValueOnce(new TypeError('Failed to fetch'))
      .mockResolvedValueOnce({ items: [{ username: 'ana' }], hasMore: false })
    renderIn(<CommunityMembersList community={community} />)
    expect(await screen.findByText('No se ha podido cargar la lista de miembros')).toBeInTheDocument()
    expect(screen.queryByText('Failed to fetch')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('ana')).toBeInTheDocument()
  })

  it('a server refusal keeps its text (T127)', async () => {
    getCommunityMembersPageRequest.mockRejectedValueOnce(Object.assign(new Error('No tienes acceso'), { status: 403 }))
    renderIn(<CommunityMembersList community={community} />)
    expect(await screen.findByText('No tienes acceso')).toBeInTheDocument()
    expect(screen.queryByText('Revisa tu conexión e inténtalo de nuevo.')).toBeNull()
  })
})
