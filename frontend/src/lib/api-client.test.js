import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiClient } from './api-client.js'
import { clearAccessToken, setAccessToken } from '../features/auth/services/auth-token.js'
import { refreshTokenRequest } from '../features/auth/services/auth.service.js'
import { setLanguage } from '../i18n/index.js'

vi.mock('../features/auth/services/auth.service.js', () => ({
  refreshTokenRequest: vi.fn(),
}))

function jsonResponse(status, body) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

describe('ApiClient', () => {
  let fetchMock
  let client

  beforeEach(() => {
    fetchMock = vi.fn()
    refreshTokenRequest.mockReset()
    vi.stubGlobal('fetch', fetchMock)
    clearAccessToken()
    client = new ApiClient(true, 'http://api.test')
  })

  it('returns the parsed JSON body and sends the bearer token', async () => {
    setAccessToken('token-123')
    fetchMock.mockResolvedValueOnce(jsonResponse(200, { username: 'ana' }))

    const data = await client.get('/api/users/me')

    expect(data).toEqual({ username: 'ana' })
    const [url, config] = fetchMock.mock.calls[0]
    expect(url).toBe('http://api.test/api/users/me')
    expect(config.headers.Authorization).toBe('Bearer token-123')
  })

  it('does not send the bearer token to login', async () => {
    setAccessToken('token-123')
    fetchMock.mockResolvedValueOnce(jsonResponse(200, { accessToken: 'new' }))

    await client.post('/auth/login', { username: 'ana', password: 'x' })

    expect(fetchMock.mock.calls[0][1].headers.Authorization).toBeUndefined()
  })

  // BUG-031: the caller's headers used to replace the merged object and drop Authorization
  it('keeps Authorization and the defaults when a call passes its own headers', async () => {
    setAccessToken('token-123')
    fetchMock.mockResolvedValueOnce(jsonResponse(200, {}))

    await client.get('/x', { headers: { 'X-A': '1' } })

    const { headers } = fetchMock.mock.calls[0][1]
    expect(headers.Authorization).toBe('Bearer token-123')
    expect(headers['Content-Type']).toBe('application/json')
    expect(headers['X-A']).toBe('1')
  })

  // T131c: the server answers its errors in the language of the interface
  it('sends the active language as Accept-Language', async () => {
    fetchMock.mockImplementation(async () => jsonResponse(200, {}))

    await client.get('/x')
    setLanguage('en')
    await client.get('/x')
    setLanguage('es')

    expect(fetchMock.mock.calls[0][1].headers['Accept-Language']).toBe('es')
    expect(fetchMock.mock.calls[1][1].headers['Accept-Language']).toBe('en')
  })

  it('lets the caller replace Accept and still sends the token', async () => {
    setAccessToken('token-123')
    fetchMock.mockResolvedValueOnce(jsonResponse(200, {}))

    await client.get('/x', { headers: { Accept: 'text/calendar' } })

    const { headers } = fetchMock.mock.calls[0][1]
    expect(headers.Accept).toBe('text/calendar')
    expect(headers.Authorization).toBe('Bearer token-123')
  })

  it('still sends no token to login even if the caller passes headers', async () => {
    setAccessToken('token-123')
    fetchMock.mockResolvedValueOnce(jsonResponse(200, {}))

    await client.post('/auth/login', {}, { headers: { 'X-A': '1' } })

    const { headers } = fetchMock.mock.calls[0][1]
    expect(headers.Authorization).toBeUndefined()
    expect(headers['X-A']).toBe('1')
  })

  it('turns a ProblemDetail error into an Error with message, status and field errors', async () => {
    fetchMock.mockResolvedValueOnce(
      jsonResponse(409, {
        title: 'Conflict',
        detail: 'Username ya registrado',
        errors: { username: 'Username ya registrado' },
      }),
    )

    await expect(client.post('/auth/register', {})).rejects.toMatchObject({
      message: 'Username ya registrado',
      status: 409,
      errors: { username: 'Username ya registrado' },
    })
  })

  it('refreshes the token after a 401 and retries the request once', async () => {
    refreshTokenRequest.mockResolvedValueOnce(true)
    fetchMock
      .mockResolvedValueOnce(jsonResponse(401, { detail: 'Token expirado' }))
      .mockResolvedValueOnce(jsonResponse(200, { ok: true }))

    const data = await client.get('/api/users/me')

    expect(data).toEqual({ ok: true })
    expect(refreshTokenRequest).toHaveBeenCalledTimes(1)
    expect(fetchMock).toHaveBeenCalledTimes(2)
  })

  it('does not refresh on 403: it is a permission error, not an expired session', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse(403, { detail: 'No tienes permiso para acceder a este chat' }))

    await expect(client.get('/api/conversations/1/messages')).rejects.toMatchObject({
      message: 'No tienes permiso para acceder a este chat',
      status: 403,
    })
    expect(refreshTokenRequest).not.toHaveBeenCalled()
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('exposes the ProblemDetail code, e.g. EMAIL_NOT_VERIFIED', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse(403, { detail: 'Verifica tu email para poder hacer esto', code: 'EMAIL_NOT_VERIFIED' }))

    const onNotVerified = vi.fn()
    client.setEmailNotVerifiedCallback(onNotVerified)

    await expect(client.post('/api/posts', {})).rejects.toMatchObject({ status: 403, code: 'EMAIL_NOT_VERIFIED' })
    expect(onNotVerified).toHaveBeenCalledTimes(1)
  })

  it('logs out and rejects when the refresh fails', async () => {
    const logout = vi.fn()
    client.setLogoutCallback(logout)
    refreshTokenRequest.mockResolvedValueOnce(false)
    fetchMock.mockResolvedValueOnce(jsonResponse(401, { detail: 'Token expirado' }))

    await expect(client.get('/api/users/me')).rejects.toMatchObject({
      message: 'Session expired',
      status: 401,
    })
    expect(logout).toHaveBeenCalledTimes(1)
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('keeps the session when the refresh cannot reach the server (BUG-055)', async () => {
    const logout = vi.fn()
    client.setLogoutCallback(logout)
    const networkError = Object.assign(new Error('Failed to fetch'), { transient: true })
    refreshTokenRequest.mockRejectedValueOnce(networkError)
    fetchMock.mockResolvedValueOnce(jsonResponse(401, { detail: 'Token expirado' }))

    await expect(client.get('/api/users/me')).rejects.toMatchObject({ message: 'Failed to fetch', transient: true })
    expect(logout).not.toHaveBeenCalled()
    expect(refreshTokenRequest).toHaveBeenCalledWith({ rethrowTransient: true })
  })

  it('refreshSession throws on a transient failure instead of logging out', async () => {
    const logout = vi.fn()
    client.setLogoutCallback(logout)
    refreshTokenRequest.mockRejectedValueOnce(Object.assign(new Error('502'), { transient: true, status: 502 }))

    await expect(client.refreshSession()).rejects.toMatchObject({ status: 502 })
    expect(logout).not.toHaveBeenCalled()
  })

  it('exposes Retry-After (seconds) on a 429 error', async () => {
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ detail: 'Espera' }), {
      status: 429,
      headers: { 'Content-Type': 'application/json', 'Retry-After': '3600' },
    }))
    await expect(client.post('/api/x', {})).rejects.toMatchObject({ status: 429, retryAfter: 3600, message: 'Espera' })
  })

  it('returns a Blob with the token and without leaking responseType to fetch when asked for a blob', async () => {
    setAccessToken('tok')
    fetchMock.mockResolvedValue(new Response('{"a":1}', { status: 200, headers: { 'Content-Type': 'application/json' } }))
    const blob = await client.get('/api/users/me/export', { responseType: 'blob' })
    expect(blob).toBeInstanceOf(Blob)
    const config = fetchMock.mock.calls[0][1]
    expect(config.headers.Authorization).toBe('Bearer tok')
    expect(config.responseType).toBeUndefined()
  })
})
