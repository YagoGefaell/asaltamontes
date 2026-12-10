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
vi.mock('./ProfileTabs', () => ({
  ProfilePosts: () => <div>tab-publicaciones</div>,
  ProfileEvents: () => <div>tab-eventos</div>,
  ProfileCommunities: () => <div>tab-comunidades</div>,
}))

const data = {
  username: 'ana',
  fullName: 'Ana Pérez',
  bio: 'Corro por el Moncayo',
  city: 'Zaragoza',
  runningLevel: 'INTERMEDIATE', // an old cached response: never shown (D-045)
  attendedCount: 12,
}

const renderProfile = (props) => render(<MemoryRouter><Profile {...props} /></MemoryRouter>)

beforeEach(() => navigate.mockClear())

describe('Profile (own)', () => {
  it('shows the Instagram-style header, no filler text and the content tabs', () => {
    renderProfile({ userData: data, isOwnProfile: true })
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('ana')
    expect(screen.queryByText('@ana')).toBeNull()
    expect(screen.getByText('Ana Pérez')).toBeTruthy()
    expect(screen.getByText('Corro por el Moncayo')).toBeTruthy()
    expect(screen.queryByText('Intermedia')).toBeNull()
    expect(screen.queryByText(/nivel/i)).toBeNull()
    expect(screen.queryByText(/Aquí podrías/)).toBeNull()
    expect(screen.getByRole('button', { name: 'Editar perfil' })).toBeTruthy()
    // T86a: «Primeros pasos» lives on her own profile
    expect(screen.getByText('primeros-pasos')).toBeTruthy()
    expect(screen.getByText('tab-publicaciones')).toBeTruthy()
    fireEvent.click(screen.getByRole('tab', { name: 'Quedadas' }))
    expect(screen.getByText('tab-eventos')).toBeTruthy()
    fireEvent.click(screen.getByRole('tab', { name: 'Comunidades' }))
    expect(screen.getByText('tab-comunidades')).toBeTruthy()
  })

  it('uses the counters of the session and links them to the lists', () => {
    renderProfile({ userData: data, isOwnProfile: true })
    expect(screen.getByText('7')).toBeTruthy()
    expect(screen.getByText('3')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: 'Ver seguidoras' }))
    expect(navigate).toHaveBeenCalledWith('/me/followers')
    fireEvent.click(screen.getByRole('button', { name: 'Ver a quién sigues' }))
    expect(navigate).toHaveBeenCalledWith('/me/following')
    // T90: and the events she went to, which she can always open
    fireEvent.click(screen.getByRole('button', { name: 'Ver las 12 quedadas a las que has ido' }))
    expect(navigate).toHaveBeenCalledWith('/me/attended')
    fireEvent.click(screen.getByRole('button', { name: 'Editar perfil' }))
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
  it('offers follow and message, and shows the tabs of what she organizes and her public communities', () => {
    renderProfile({ userData: data, isOwnProfile: false, onBack: vi.fn() })
    expect(screen.getByRole('button', { name: 'Seguir' })).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Mensaje' })).toBeTruthy()
    expect(screen.queryByText('primeros-pasos')).toBeNull()
    expect(screen.getByRole('tablist')).toBeTruthy()
    expect(screen.getByText('tab-publicaciones')).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Nueva publicación' })).toBeNull()
  })

  it('shows only how many events she went to, never her followers or following (D-072)', () => {
    renderProfile({ userData: { ...data, followersCount: 99, followingCount: 98 }, isOwnProfile: false, onBack: vi.fn() })
    expect(screen.getByText('12')).toBeTruthy()
    expect(screen.getByText('Quedadas', { selector: '.pf-stat__label' })).toBeTruthy()
    expect(screen.queryByText('Seguidoras')).toBeNull()
    expect(screen.queryByText('Siguiendo')).toBeNull()
    expect(screen.queryByText('99')).toBeNull()
    expect(screen.queryByText('7')).toBeNull()
    // Not her friend: the number, without a way to see which ones
    expect(screen.queryByRole('button', { name: /quedadas a las que ha ido/ })).toBeNull()
  })

  it('lets her friends open which events she went to', () => {
    renderProfile({ userData: { ...data, canViewAttended: true }, isOwnProfile: false, onBack: vi.fn() })
    fireEvent.click(screen.getByRole('button', { name: 'Ver las 12 quedadas a las que ha ido' }))
    expect(navigate).toHaveBeenCalledWith('/users/ana/attended')
  })

  it('shows a private profile as locked: lock, request button, no tabs and no lists', () => {
    renderProfile({ userData: { ...data, isPublicProfile: false, canViewContent: false }, isOwnProfile: false, onBack: vi.fn() })
    expect(screen.getByLabelText('Perfil privado')).toBeTruthy()
    expect(screen.getByText('Este perfil es privado')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Solicitar' })).toBeTruthy()
    expect(screen.queryByRole('tablist')).toBeNull()
    expect(screen.queryByText('tab-eventos')).toBeNull()
    // The header stays: name and how many events she went to
    expect(screen.getByText('Ana Pérez')).toBeTruthy()
    expect(screen.getByText('12')).toBeTruthy()
  })

  it('shows "Solicitado" while the request waits', () => {
    renderProfile({ userData: { ...data, isPublicProfile: false, canViewContent: false, isFollowRequested: true }, isOwnProfile: false, onBack: vi.fn() })
    expect(screen.getByRole('button', { name: 'Solicitado' })).toBeTruthy()
  })

  it('keeps the lock icon but opens the tabs for an approved follower', () => {
    renderProfile({ userData: { ...data, isPublicProfile: false, canViewContent: true, isFollowing: true }, isOwnProfile: false, onBack: vi.fn() })
    expect(screen.getByLabelText('Perfil privado')).toBeTruthy()
    expect(screen.getByText('tab-publicaciones')).toBeTruthy()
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
