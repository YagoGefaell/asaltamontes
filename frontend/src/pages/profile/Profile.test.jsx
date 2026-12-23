import { render, screen, fireEvent, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Profile from './Profile.jsx'

const navigate = vi.fn()
vi.mock('react-router-dom', async (orig) => ({ ...(await orig()), useNavigate: () => navigate }))
vi.mock('../../features/auth/hooks/useAuth', () => ({
  useAuth: () => ({ currentUser: { username: 'yo', followersCount: 7, followingCount: 3 }, setCurrentUser: vi.fn() }),
}))
vi.mock('../../features/users/hooks/useUserProfile', () => ({ useUserProfile: () => ({ userProfile: null, loading: false }) }))
vi.mock('../../features/users/services/users.service', () => ({ blockUserRequest: vi.fn(), unblockUserRequest: vi.fn() }))
import { blockUserRequest } from '../../features/users/services/users.service'
vi.mock('../../features/messages/services/messages.service', () => ({
  getPrivateConversationRequest: vi.fn().mockResolvedValue(null),
  muteChatRequest: vi.fn(),
  unmuteChatRequest: vi.fn(),
}))
import { getPrivateConversationRequest, muteChatRequest, unmuteChatRequest } from '../../features/messages/services/messages.service'
vi.mock('../../features/users/components/ProfileFollowButton', () => ({
  default: ({ isPrivate, isFollowRequested }) => <button>{isFollowRequested ? 'Solicitado' : isPrivate ? 'Solicitar' : 'Seguir'}</button>,
}))
vi.mock('../../features/users/components/ProfileFirstSteps', () => ({ default: () => <div>primeros-pasos</div> }))
vi.mock('../../features/events/services/events.service', () => ({ getUserEventsRequest: vi.fn(), getMyDraftsRequest: vi.fn() }))
vi.mock('../../features/communities/services/communities.service', () => ({ getMyCommunitiesRequest: vi.fn(), getUserCommunitiesRequest: vi.fn() }))
vi.mock('../../features/posts/services/posts.service', () => ({ getUserPostsRequest: vi.fn() }))
vi.mock('../../features/events/components/EventCard', () => ({ default: ({ event }) => <article>{event.title}</article> }))
vi.mock('../../features/posts/components/PostCard', () => ({ default: ({ post }) => <article>{post.text}</article> }))
import { getMyDraftsRequest, getUserEventsRequest } from '../../features/events/services/events.service'
import { getMyCommunitiesRequest, getUserCommunitiesRequest } from '../../features/communities/services/communities.service'
import { getUserPostsRequest } from '../../features/posts/services/posts.service'
import i18n from '../../i18n/index.js'

const data = {
  username: 'ana',
  fullName: 'Ana Pérez',
  bio: 'Corro por el Moncayo',
  city: 'Zaragoza',
  runningLevel: 'INTERMEDIATE', // an old cached response: never shown (D-045)
  followersCount: 12,
  followingCount: 5,
}

const renderProfile = (props) => render(<MemoryRouter><Profile {...props} /></MemoryRouter>)

const empty = { items: [], hasMore: false, page: 0 }
const withContent = () => {
  getUserEventsRequest.mockResolvedValue({ items: [{ id: 'e1', title: 'Rodaje del martes' }], hasMore: false, page: 0 })
  getUserCommunitiesRequest.mockResolvedValue({ items: [{ id: 'c1', slug: 'cabras', name: 'Cabras' }], hasMore: false })
  getMyCommunitiesRequest.mockResolvedValue({ items: [{ id: 'c1', slug: 'cabras', name: 'Cabras' }], hasMore: false })
  getUserPostsRequest.mockResolvedValue({ items: [{ id: 'p1', text: 'Niebla' }], nextBefore: null })
}
const sectionTitles = () => screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)

beforeEach(() => {
  navigate.mockClear()
  getMyDraftsRequest.mockResolvedValue(empty)
  withContent()
})

describe('Profile (own)', () => {
  it('shows the header, no filler text and the sections in order, without tabs (D-079)', async () => {
    renderProfile({ userData: { ...data, attendedCount: 2 }, isOwnProfile: true })
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('ana')
    expect(screen.queryByText('@ana')).toBeNull()
    expect(screen.getByText('Ana Pérez')).toBeTruthy()
    expect(screen.getByText('Corro por el Moncayo')).toBeTruthy()
    expect(screen.queryByText('Intermedia')).toBeNull()
    expect(screen.queryByText(/nivel/i)).toBeNull()
    expect(screen.queryByText(/Aquí podrías/)).toBeNull()
    // T116 (PR 532): «Editar» · «Compartir perfil», side by side like Seguir · Mensaje
    const actions = screen.getByRole('button', { name: 'Editar' }).closest('.pf-actions')
    expect([...actions.querySelectorAll('button')].map((b) => b.textContent)).toEqual(['Editar', 'Compartir perfil'])
    // T86a: «Primeros pasos» lives on her own profile
    expect(screen.getByText('primeros-pasos')).toBeTruthy()
    expect(screen.queryByRole('tablist')).toBeNull()
    expect(await screen.findByText('Niebla')).toBeTruthy()
    await screen.findByText('Rodaje del martes')
    expect(sectionTitles()).toEqual(['Quedadas', 'Comunidades', 'Publicaciones'])
    // Her own communities, all of them
    expect(getMyCommunitiesRequest).toHaveBeenCalled()
  })

  it('speaks English when the interface is in English (T131)', async () => {
    i18n.changeLanguage('en')
    getUserEventsRequest.mockResolvedValue(empty)
    getMyCommunitiesRequest.mockResolvedValue(empty)
    getUserPostsRequest.mockResolvedValue({ items: [], nextBefore: null })
    renderProfile({ userData: { ...data, attendedCount: 2 }, isOwnProfile: true })
    const actions = screen.getByRole('button', { name: 'Edit' }).closest('.pf-actions')
    expect([...actions.querySelectorAll('button')].map((b) => b.textContent)).toEqual(['Edit', 'Share profile'])
    expect(screen.getByText('Followers')).toBeTruthy()
    expect(screen.getByText("meetups you've been to")).toBeTruthy()
    expect(await screen.findByText(/You haven.t posted anything yet/)).toBeTruthy()
    expect(await screen.findByText(/You.re not in any community yet/)).toBeTruthy()
    expect(sectionTitles()).toEqual(['Meetups', 'Communities', 'Posts'])
  })

  it('shows the empty sections of her own profile, each with one line', async () => {
    getUserEventsRequest.mockResolvedValue(empty)
    getMyCommunitiesRequest.mockResolvedValue(empty)
    getUserPostsRequest.mockResolvedValue({ items: [], nextBefore: null })
    renderProfile({ userData: { ...data, attendedCount: 0 }, isOwnProfile: true })
    expect(await screen.findByText(/Aún no has publicado nada/)).toBeTruthy()
    expect(await screen.findByText(/Aún no estás en ninguna comunidad/)).toBeTruthy()
    // Before her first quedada nothing: «Apúntate a una quedada» is in «Primeros pasos» (Yago, PR 464 and 489)
    expect(screen.queryByText(/Aún no has ido a ninguna quedada/)).toBeNull()
    expect(sectionTitles()).toEqual(['Comunidades', 'Publicaciones'])
  })

  // T127: the three sections failing for the connection make a single notice that reloads them all
  it('without network, one notice for the three sections, and «Reintentar» reloads them all', async () => {
    const offline = () => new TypeError('Failed to fetch')
    getUserEventsRequest.mockRejectedValueOnce(offline())
    getMyCommunitiesRequest.mockRejectedValueOnce(offline())
    getUserPostsRequest.mockRejectedValueOnce(offline())
    renderProfile({ userData: { ...data, attendedCount: 2 }, isOwnProfile: true })
    expect(await screen.findByText('No se ha podido cargar tu perfil')).toBeTruthy()
    expect(screen.getAllByRole('button', { name: 'Reintentar' })).toHaveLength(1)
    expect(screen.queryByText('Failed to fetch')).toBeNull()
    expect(screen.queryByRole('heading', { level: 2 })).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('Niebla')).toBeTruthy()
    expect(await screen.findByText('Rodaje del martes')).toBeTruthy()
    expect(await screen.findByText('Cabras')).toBeTruthy()
    expect(screen.queryByText('No se ha podido cargar tu perfil')).toBeNull()
  })

  it('without network in one section only, that section says so in Spanish with its own retry (T127)', async () => {
    getMyCommunitiesRequest.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    renderProfile({ userData: { ...data, attendedCount: 2 }, isOwnProfile: true })
    expect(await screen.findByText('Niebla')).toBeTruthy()
    expect(await screen.findByText('Revisa tu conexión e inténtalo de nuevo.')).toBeTruthy()
    expect(screen.queryByText('No se ha podido cargar tu perfil')).toBeNull()
    expect(screen.getAllByRole('button', { name: 'Reintentar' })).toHaveLength(1)
  })

  it('a server refusal in a section keeps its text (T127)', async () => {
    getMyCommunitiesRequest.mockRejectedValueOnce(Object.assign(new Error('Acceso denegado'), { status: 403 }))
    renderProfile({ userData: { ...data, attendedCount: 2 }, isOwnProfile: true })
    expect(await screen.findByText('Acceso denegado')).toBeTruthy()
    expect(screen.queryByText('Revisa tu conexión e inténtalo de nuevo.')).toBeNull()
  })

  it('links her number of attended events to her list', () => {
    renderProfile({ userData: { ...data, attendedCount: 4 }, isOwnProfile: true })
    expect(screen.getByRole('link', { name: /4\s*quedadas a las que has ido/ })).toHaveAttribute('href', '/me/attended')
  })

  it('uses the counters of the session and links them to the lists', () => {
    renderProfile({ userData: data, isOwnProfile: true })
    expect(screen.getByText('7')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: 'Ver seguidoras' }))
    expect(navigate).toHaveBeenCalledWith('/me/followers')
    fireEvent.click(screen.getByRole('button', { name: 'Editar' }))
    expect(navigate).toHaveBeenCalledWith('/settings/profile')
    expect(screen.queryByRole('button', { name: 'Nueva publicación' })).toBeNull()
  })

  it('hides the bio line when she has none', () => {
    renderProfile({ userData: { ...data, bio: '' }, isOwnProfile: true })
    expect(screen.queryByText(/Agrega una bio/)).toBeNull()
    expect(screen.queryByText('Sin biografía')).toBeNull()
  })
})

describe('Profile (someone else)', () => {
  it('offers follow and message, and shows her sections without tabs', async () => {
    renderProfile({ userData: data, isOwnProfile: false, onBack: vi.fn() })
    expect(screen.getByRole('button', { name: 'Seguir' })).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Mensaje' })).toBeTruthy()
    expect(screen.queryByText('primeros-pasos')).toBeNull()
    expect(screen.queryByRole('tablist')).toBeNull()
    expect(await screen.findByText('Niebla')).toBeTruthy()
    await screen.findByText('Cabras')
    expect(sectionTitles()).toEqual(['Quedadas', 'Comunidades', 'Publicaciones'])
    expect(getUserCommunitiesRequest).toHaveBeenCalledWith('ana', expect.anything())
    expect(getMyCommunitiesRequest).not.toHaveBeenCalled()
    expect(screen.queryByRole('button', { name: 'Nueva publicación' })).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Ver seguidoras' }))
    expect(navigate).toHaveBeenCalledWith('/users/ana/followers')
  })

  it('shows the number of attended events to anyone, and the link to the list only to a friend (D-072)', async () => {
    renderProfile({ userData: { ...data, attendedCount: 9, canViewAttended: false }, isOwnProfile: false, onBack: vi.fn() })
    expect(screen.getByText('quedadas a las que ha ido')).toBeTruthy()
    expect(screen.queryByRole('link', { name: /a las que ha ido/ })).toBeNull()
    await screen.findByText('Niebla')
  })

  it('links the attended events of a friend', async () => {
    renderProfile({ userData: { ...data, attendedCount: 9, canViewAttended: true }, isOwnProfile: false, onBack: vi.fn() })
    expect(screen.getByRole('link', { name: /9\s*quedadas a las que ha ido/ })).toHaveAttribute('href', '/users/ana/attended')
    await screen.findByText('Niebla')
  })

  it('hides the empty sections of someone else, with no filler', async () => {
    getUserEventsRequest.mockResolvedValue(empty)
    getUserCommunitiesRequest.mockResolvedValue(empty)
    renderProfile({ userData: { ...data, attendedCount: 0 }, isOwnProfile: false, onBack: vi.fn() })
    await screen.findByText('Niebla')
    await waitFor(() => expect(sectionTitles()).toEqual(['Publicaciones']))
    expect(screen.queryByText(/Aún no/)).toBeNull()
  })

  it('shows a private profile as locked: lock, request button, no sections and no lists', () => {
    renderProfile({ userData: { ...data, isPublicProfile: false, canViewContent: false }, isOwnProfile: false, onBack: vi.fn() })
    expect(screen.getByLabelText('Perfil privado')).toBeTruthy()
    expect(screen.getByText('Este perfil es privado')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Solicitar' })).toBeTruthy()
    expect(screen.queryByRole('heading', { level: 2 })).toBeNull()
    expect(getUserEventsRequest).not.toHaveBeenCalled()
    expect(getUserPostsRequest).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Ver seguidoras' }).disabled).toBe(true)
    // The header stays: name and counters
    expect(screen.getByText('Ana Pérez')).toBeTruthy()
    expect(screen.getByText('12')).toBeTruthy()
  })

  it('shows "Solicitado" while the request waits', () => {
    renderProfile({ userData: { ...data, isPublicProfile: false, canViewContent: false, isFollowRequested: true }, isOwnProfile: false, onBack: vi.fn() })
    expect(screen.getByRole('button', { name: 'Solicitado' })).toBeTruthy()
  })

  it('keeps the lock icon but shows the sections to an approved follower', async () => {
    renderProfile({ userData: { ...data, isPublicProfile: false, canViewContent: true, isFollowing: true }, isOwnProfile: false, onBack: vi.fn() })
    expect(screen.getByLabelText('Perfil privado')).toBeTruthy()
    expect(await screen.findByText('Niebla')).toBeTruthy()
    expect(screen.queryByText('Este perfil es privado')).toBeNull()
  })

  it('blocks at once from the options menu, without asking, and shows the result in place', async () => {
    blockUserRequest.mockResolvedValue({})
    renderProfile({ userData: data, isOwnProfile: false, onBack: vi.fn() })
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Bloquear' }))
    await waitFor(() => expect(blockUserRequest).toHaveBeenCalledWith('ana'))
    expect(await screen.findByText('Has bloqueado a esta usuaria.')).toBeTruthy()
    expect(screen.queryByRole('menu')).toBeNull()
  })

  it('keeps the menu open and shows the error inside when blocking fails', async () => {
    blockUserRequest.mockRejectedValue(new Error('No se pudo bloquear'))
    renderProfile({ userData: data, isOwnProfile: false, onBack: vi.fn() })
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Bloquear' }))
    expect(await screen.findByText('No se pudo bloquear')).toBeTruthy()
  })

  it('mutes and unmutes the private chat from the options menu (T55c, D-049), only when there is one', async () => {
    getPrivateConversationRequest.mockResolvedValue({ conversationId: 'c1', mute: { muted: false } })
    muteChatRequest.mockResolvedValue({ muted: true, forever: true, mutedUntil: null })
    unmuteChatRequest.mockResolvedValue(undefined)
    renderProfile({ userData: data, isOwnProfile: false, onBack: vi.fn() })
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Silenciar el chat' }))
    expect(muteChatRequest).toHaveBeenCalledWith('c1')
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Dejar de silenciar el chat' }))
    expect(unmuteChatRequest).toHaveBeenCalledWith('c1')
    expect(await screen.findByRole('menuitem', { name: 'Silenciar el chat' })).toBeTruthy()
  })

  it('offers no mute when there is no chat with her yet', async () => {
    getPrivateConversationRequest.mockResolvedValue(null)
    renderProfile({ userData: data, isOwnProfile: false, onBack: vi.fn() })
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    await screen.findByRole('menuitem', { name: 'Bloquear' })
    await waitFor(() => expect(getPrivateConversationRequest).toHaveBeenCalledWith('ana'))
    expect(screen.queryByRole('menuitem', { name: /silenciar/i })).toBeNull()
  })

  it('hides the actions when she is blocked', () => {
    renderProfile({ userData: { ...data, isBlockedByMe: true }, isOwnProfile: false, onBack: vi.fn() })
    expect(screen.getByText('Has bloqueado a esta usuaria.')).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Mensaje' })).toBeNull()
  })
})
