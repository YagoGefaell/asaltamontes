import { beforeEach, describe, expect, it, vi } from 'vitest'
import { getEventCalendarRequest } from './events.service.js'
import { clearAccessToken, setAccessToken } from '../../auth/services/auth-token.js'

// BUG-031: with the REAL api client (only fetch is mocked) the .ics download must carry the bearer token
describe('getEventCalendarRequest with the real api client', () => {
  beforeEach(() => {
    clearAccessToken()
    vi.unstubAllGlobals()
  })

  it('asks for text/calendar and sends Authorization', async () => {
    setAccessToken('token-123')
    const fetchMock = vi.fn().mockResolvedValue(
      new Response('BEGIN:VCALENDAR\r\n', { status: 200, headers: { 'Content-Type': 'text/calendar' } }),
    )
    vi.stubGlobal('fetch', fetchMock)

    await getEventCalendarRequest('e1')

    const [url, config] = fetchMock.mock.calls[0]
    expect(url).toContain('/api/events/e1.ics')
    expect(config.headers.Accept).toBe('text/calendar')
    expect(config.headers.Authorization).toBe('Bearer token-123')
  })
})
