import { beforeEach, describe, expect, it, vi } from 'vitest'

const post = vi.fn()
const get = vi.fn()
vi.mock('../../../lib/api-client.js', () => ({
  apiClient: {},
  authApiClient: { post: (...args) => post(...args), get: (...args) => get(...args) },
}))

import { getRegistrationModeRequest, loginWithGoogleRequest, registerRequest, refreshTokenRequest } from './auth.service.js'

describe('refreshTokenRequest (BUG-055)', () => {
  beforeEach(() => post.mockReset())

  it.each([401, 403])('reports a rejected session on %i', async (status) => {
    post.mockRejectedValueOnce(Object.assign(new Error('no'), { status }))

    await expect(refreshTokenRequest({ rethrowTransient: true })).resolves.toBe(false)
  })

  it.each([
    ['network error', new Error('Failed to fetch')],
    ['timeout', Object.assign(new Error('Request timeout'), { code: 'TIMEOUT' })],
    ['502 during a deploy', Object.assign(new Error('Bad gateway'), { status: 502 })],
  ])('throws a transient error on %s when asked to', async (_name, error) => {
    post.mockRejectedValueOnce(error)

    await expect(refreshTokenRequest({ rethrowTransient: true })).rejects.toMatchObject({ transient: true })
  })

  it('keeps returning false for the callers that do not ask for transient errors', async () => {
    post.mockRejectedValueOnce(new Error('Failed to fetch'))

    await expect(refreshTokenRequest()).resolves.toBe(false)
  })
})

describe('invitations (T25b)', () => {
  beforeEach(() => { post.mockReset(); get.mockReset() })

  it('reads the registration mode and assumes INVITE_ONLY if it cannot', async () => {
    get.mockResolvedValueOnce({ mode: 'OPEN' })
    await expect(getRegistrationModeRequest()).resolves.toBe('OPEN')
    get.mockRejectedValueOnce(new Error('down'))
    await expect(getRegistrationModeRequest()).resolves.toBe('INVITE_ONLY')
  })

  it('sends inviteCode only when there is one', async () => {
    post.mockResolvedValue({})
    const user = { fullName: 'A', username: 'a', email: 'a@a.es', password: 'p', confirmPassword: 'p' }
    await registerRequest({ ...user, inviteCode: 'K7MQ2XW9TH' })
    expect(post).toHaveBeenLastCalledWith('/auth/register', { ...user, inviteCode: 'K7MQ2XW9TH' })
    await registerRequest({ ...user, inviteCode: '' })
    expect(post).toHaveBeenLastCalledWith('/auth/register', user)
    await loginWithGoogleRequest('oauth', 'K7MQ2XW9TH')
    expect(post.mock.lastCall[1]).toEqual({ code: 'oauth', inviteCode: 'K7MQ2XW9TH' })
  })

  it('keeps the INVITE_* error code instead of a generic message', async () => {
    post.mockRejectedValue(Object.assign(new Error('x'), { status: 400, code: 'INVITE_INVALID' }))
    await expect(registerRequest({})).rejects.toMatchObject({ code: 'INVITE_INVALID' })
    await expect(loginWithGoogleRequest('c')).rejects.toMatchObject({ code: 'INVITE_INVALID' })
  })
})
