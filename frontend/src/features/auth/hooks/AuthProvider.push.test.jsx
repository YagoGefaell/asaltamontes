import { act, render } from '@testing-library/react'
import { useContext, useEffect } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import AuthProvider from './AuthProvider'
import { AuthContext } from './auth.context'
import { apiClient } from '../../../lib/api-client.js'
import * as authService from '../services/auth.service.js'
import * as webPush from '../../push/webPush.js'

// T42c: logging out removes the push device BEFORE the session ends (the call needs it)
vi.mock('../../messages/hooks/useWebSocket.js', () => ({
  useWebSocket: () => ({ sendMessage: vi.fn(), websocketClient: null, websocketConnected: false, websocketStatus: 'idle' }),
}))
vi.mock('../../users/services/users.service.js', () => ({ getMeRequest: vi.fn().mockResolvedValue(null) }))
vi.mock('../services/auth.service.js', () => ({
  registerRequest: vi.fn(),
  loginRequest: vi.fn(),
  logoutRequest: vi.fn(),
  verifySessionRequest: vi.fn(),
  refreshTokenRequest: vi.fn(),
  loginWithGoogleRequest: vi.fn(),
  completeGoogleSignupRequest: vi.fn(),
}))
vi.mock('../../push/webPush.js', () => ({
  unregisterThisDevice: vi.fn(),
  dropLocalSubscription: vi.fn(),
}))

const holder = {}
function Grab() {
  const context = useContext(AuthContext)
  useEffect(() => { holder.auth = context })
  return null
}

async function renderProvider() {
  await act(async () => { render(<AuthProvider><Grab /></AuthProvider>) })
}

beforeEach(() => {
  authService.verifySessionRequest.mockResolvedValue(true)
  authService.logoutRequest.mockResolvedValue(undefined)
  webPush.unregisterThisDevice.mockResolvedValue(undefined)
  webPush.dropLocalSubscription.mockResolvedValue(null)
})

describe('AuthProvider and push devices', () => {
  it('unregisters this device before it closes the session', async () => {
    await renderProvider()

    await act(async () => { await holder.auth.logout() })

    expect(webPush.unregisterThisDevice).toHaveBeenCalledTimes(1)
    expect(webPush.unregisterThisDevice.mock.invocationCallOrder[0]).toBeLessThan(authService.logoutRequest.mock.invocationCallOrder[0])
    expect(holder.auth.isAuthenticated).toBe(false)
  })

  it('leaves the app even if the server logout fails', async () => {
    authService.logoutRequest.mockRejectedValue(new Error('offline'))
    await renderProvider()

    await act(async () => { await holder.auth.logout().catch(() => {}) })

    expect(holder.auth.isAuthenticated).toBe(false)
  })

  it('drops the browser subscription when the session expires (the server cannot be told any more)', async () => {
    await renderProvider()

    act(() => { apiClient.logoutCallback() })

    expect(webPush.dropLocalSubscription).toHaveBeenCalledTimes(1)
    expect(webPush.unregisterThisDevice).not.toHaveBeenCalled()
  })
})
