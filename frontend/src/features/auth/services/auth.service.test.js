import { beforeEach, describe, expect, it, vi } from 'vitest'

const post = vi.fn()
const get = vi.fn()
vi.mock('../../../lib/api-client.js', () => ({
  apiClient: {},
  authApiClient: { post: (...args) => post(...args), get: (...args) => get(...args) },
}))

import {
  completeGoogleSignupRequest, getRegistrationModeRequest, loginRequest, loginWithGoogleRequest, registerRequest, refreshTokenRequest,
} from './auth.service.js'
import { clearAccessToken, getAccessToken } from './auth-token.js'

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

describe('loginRequest (T123)', () => {
  beforeEach(() => post.mockReset())

  it('falls back to the same message as the server when the error has none', async () => {
    post.mockRejectedValueOnce(Object.assign(new Error(''), { status: 401 }))

    await expect(loginRequest({ username: 'ana_p', password: 'x' }))
      .rejects.toThrow('La usuaria o la contraseña no son correctas')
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
  })

  it('keeps the INVITE_* error code instead of a generic message', async () => {
    post.mockRejectedValue(Object.assign(new Error('x'), { status: 400, code: 'INVITE_INVALID' }))
    await expect(registerRequest({})).rejects.toMatchObject({ code: 'INVITE_INVALID' })
  })
})

describe('Google sign-up in two steps (BUG-112)', () => {
  beforeEach(() => { post.mockReset(); clearAccessToken() })

  it('sends only the OAuth code to /auth/google, and stores the token of an existing account', async () => {
    post.mockResolvedValue({ accessToken: 'access-1' })

    await expect(loginWithGoogleRequest('oauth')).resolves.toBeNull()

    expect(post.mock.lastCall.slice(0, 2)).toEqual(['/auth/google', { code: 'oauth' }])
    expect(getAccessToken()).toBe('access-1')
  })

  it('returns the pending sign-up of a new email without storing any session', async () => {
    const pending = { signupRequired: true, signupToken: 't', email: 'a@gmail.com', fullName: 'Ana', suggestedUsername: 'ana' }
    post.mockResolvedValue(pending)

    await expect(loginWithGoogleRequest('oauth')).resolves.toEqual(pending)

    expect(getAccessToken()).toBeFalsy()
  })

  it('completes the sign-up with the token and stores the session; sends the invitation only when there is one', async () => {
    post.mockResolvedValue({ accessToken: 'access-2' })
    const data = { signupToken: 't', fullName: 'Ana', username: 'ana', acceptedTermsVersion: '2026-11-03' }

    await completeGoogleSignupRequest({ ...data, inviteCode: 'K7MQ2XW9TH' })
    expect(post.mock.lastCall.slice(0, 2)).toEqual(['/auth/google/complete', { ...data, inviteCode: 'K7MQ2XW9TH' }])
    expect(getAccessToken()).toBe('access-2')

    await completeGoogleSignupRequest({ ...data, inviteCode: '' })
    expect(post.mock.lastCall[1]).toEqual(data)
  })

  it.each([
    ['INVITE_INVALID', { status: 400, code: 'INVITE_INVALID' }],
    ['TERMS_REQUIRED', { status: 400, code: 'TERMS_REQUIRED' }],
    ['GOOGLE_SIGNUP_INVALID', { status: 400, code: 'GOOGLE_SIGNUP_INVALID' }],
    ['field errors', { status: 409, errors: { username: 'Username ya registrado' } }],
    ['409', { status: 409 }],
  ])('keeps the %s error so the form can react', async (_name, extra) => {
    post.mockRejectedValue(Object.assign(new Error('x'), extra))

    await expect(completeGoogleSignupRequest({})).rejects.toMatchObject(extra)
  })

  it('turns any other failure into a plain message', async () => {
    post.mockRejectedValue(Object.assign(new Error('Failed to fetch'), { status: 500 }))

    await expect(completeGoogleSignupRequest({})).rejects.toThrow('Error al crear la cuenta')
  })
})
