import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createQueryClient } from './queryClient'
import { queryKeys } from './queryKeys'

const auth = vi.hoisted(() => ({ value: { currentUser: { username: 'yo' }, isAuthenticated: true, incrementFollowing: vi.fn(), decrementFollowing: vi.fn() } }))
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => auth.value }))
const users = vi.hoisted(() => ({ getUserByUsername: vi.fn(), followUserRequest: vi.fn(), unfollowUserRequest: vi.fn() }))
vi.mock('../../features/users/services/users.service', () => users)
// The profile screen itself is not under test: a stub that shows the data and the follow button
vi.mock('../../pages/profile/Profile', async () => {
  const { default: ProfileFollowButton } = await import('../../features/users/components/ProfileFollowButton')
  return {
    default: ({ userData, loading }) => (loading ? <p>cargando</p> : (
      <div>
        <p>{userData?.username} · {userData?.followersCount} seguidoras</p>
        <ProfileFollowButton username={userData?.username} isFollowing={userData?.isFollowing} />
      </div>
    )),
  }
})

import UserProfile from '../../pages/profile/UserProfile'
import QueryCacheReset from './QueryCacheReset'

function renderAt(queryClient, path = '/users/ana') {
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[path]}>
        <Routes><Route path="/users/:username" element={<UserProfile />} /></Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  auth.value = { ...auth.value, isAuthenticated: true }
})

describe('data cache (T36a)', () => {
  it('coming back to a profile shows it from the cache, without asking again while it is fresh', async () => {
    users.getUserByUsername.mockResolvedValue({ username: 'ana', followersCount: 3, isFollowing: false })
    const queryClient = createQueryClient()
    const first = renderAt(queryClient)
    expect(await screen.findByText('ana · 3 seguidoras')).toBeTruthy()
    first.unmount()

    renderAt(queryClient)
    expect(screen.getByText('ana · 3 seguidoras')).toBeTruthy()
    expect(users.getUserByUsername).toHaveBeenCalledTimes(1)
  })

  it('following her refreshes her profile, so the new counter shows without reloading', async () => {
    users.getUserByUsername.mockResolvedValueOnce({ username: 'ana', followersCount: 3, isFollowing: false })
      .mockResolvedValueOnce({ username: 'ana', followersCount: 4, isFollowing: true })
    users.followUserRequest.mockResolvedValue({ status: 'FOLLOWING' })
    renderAt(createQueryClient())
    await screen.findByText('ana · 3 seguidoras')

    fireEvent.click(screen.getByRole('button', { name: 'Seguir a ana' }))

    expect(await screen.findByText('ana · 4 seguidoras')).toBeTruthy()
    expect(users.getUserByUsername).toHaveBeenCalledTimes(2)
  })

  it('logging out empties the cache: nothing of the previous user stays', async () => {
    const queryClient = createQueryClient()
    queryClient.setQueryData(queryKeys.me(), { username: 'yo' })
    const tree = () => <QueryClientProvider client={queryClient}><QueryCacheReset /></QueryClientProvider>
    const { rerender } = render(tree())

    auth.value = { ...auth.value, isAuthenticated: false }
    act(() => rerender(tree()))

    await waitFor(() => expect(queryClient.getQueryData(queryKeys.me())).toBeUndefined())
  })
})
