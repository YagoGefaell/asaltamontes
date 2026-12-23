import { act, renderHook, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { useState } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/users.service.js', () => ({
  getMeRequest: vi.fn(),
  updateUserProfileRequest: vi.fn(),
  clearHomeZoneRequest: vi.fn(),
  getUsersByUsername: vi.fn(),
  getUserByUsername: vi.fn(),
}))

import { getMeRequest, updateUserProfileRequest } from '../services/users.service.js'
import { AuthContext } from '../../auth/hooks/auth.context'
import { useAuth } from '../../auth/hooks/useAuth.js'
import { UserProfileProvider } from './UserProfileProvider.jsx'
import { useUserProfile } from './useUserProfile.js'
import i18n, { LANGUAGE_KEY } from '../../../i18n/index.js'

const ana = { username: 'ana', fullName: 'Ana', followingCount: 3 }

function Wrapper({ children }) {
  const [currentUser, setCurrentUser] = useState(ana)
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return (
    <QueryClientProvider client={queryClient}>
      <AuthContext.Provider value={{ isAuthenticated: true, currentUser, setCurrentUser }}>
        <UserProfileProvider>{children}</UserProfileProvider>
      </AuthContext.Provider>
    </QueryClientProvider>
  )
}

const renderBoth = () => renderHook(() => ({ auth: useAuth(), profile: useUserProfile() }), { wrapper: Wrapper })

beforeEach(() => {
  vi.clearAllMocks()
  getMeRequest.mockResolvedValue(ana)
})

describe('UserProfileProvider.updateUserProfile', () => {
  it('BUG-198: the session takes the new username (and keeps what the answer does not bring)', async () => {
    updateUserProfileRequest.mockResolvedValue({ username: 'ana_monte', fullName: 'Ana Monte' })
    const { result } = renderBoth()
    await waitFor(() => expect(result.current.profile.userProfile).toEqual(ana))

    await act(() => result.current.profile.updateUserProfile({ username: 'ana_monte', fullName: 'Ana Monte' }))

    expect(result.current.auth.currentUser).toEqual({ username: 'ana_monte', fullName: 'Ana Monte', followingCount: 3 })
    expect(result.current.profile.userProfile.username).toBe('ana_monte')
  })

  it('BUG-197: a refused change is thrown with its errors and leaves the session as it was', async () => {
    const refused = Object.assign(new Error('Username ya registrado'), { status: 409, errors: { username: 'Username ya registrado' } })
    updateUserProfileRequest.mockRejectedValue(refused)
    const { result } = renderBoth()

    await expect(result.current.profile.updateUserProfile({ username: 'eva' })).rejects.toBe(refused)
    expect(result.current.auth.currentUser).toEqual(ana)
  })
})

describe('language of her account (T131)', () => {
  it('the language she chose on another device wins over this browser', async () => {
    getMeRequest.mockResolvedValue({ ...ana, locale: 'en' })
    renderBoth()
    await waitFor(() => expect(i18n.language).toBe('en'))
    expect(window.localStorage.getItem(LANGUAGE_KEY)).toBe('en')
  })

  it('without a chosen language this device keeps its own', async () => {
    getMeRequest.mockResolvedValue({ ...ana, locale: null })
    const { result } = renderBoth()
    await waitFor(() => expect(result.current.profile.userProfile).toEqual({ ...ana, locale: null }))
    expect(i18n.language).toBe('es')
  })
})
