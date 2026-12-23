import { describe, expect, it, vi } from 'vitest'

vi.mock('../../../lib/api-client.js', async (importOriginal) => ({
  ...(await importOriginal()),
  apiClient: { get: vi.fn(), post: vi.fn() },
}))

import { apiClient } from '../../../lib/api-client.js'
import {
  buildEventsQuery, getEventAttendeesRequest, getEventCalendarRequest, getEventChatRequest, getEventsInBoundsRequest, getEventsRequest, toBounds, joinEventRequest, leaveEventRequest,
  getEventRequest, maybeEventRequest, eventSharedRequest,
} from './events.service.js'

describe('buildEventsQuery', () => {
  it('sends only the filters that have a value', () => {
    const params = buildEventsQuery({ page: 2, type: 'RACE', city: '  Madrid ', mine: true })
    expect(params.get('page')).toBe('2')
    expect(params.get('type')).toBe('RACE')
    expect(params.get('city')).toBe('Madrid')
    expect(params.get('attending')).toBe('me')
    expect(params.has('from')).toBe(false)
    expect(params.has('q')).toBe(false)
  })

  it('sends q trimmed, and only from 2 characters on (the API rejects shorter text)', () => {
    expect(buildEventsQuery({ q: '  cafe ' }).get('q')).toBe('cafe')
    expect(buildEventsQuery({ q: ' c ' }).has('q')).toBe(false)
  })

  it('does not send attending when "mis quedadas" is off', () => {
    expect(buildEventsQuery({ mine: false }).has('attending')).toBe(false)
  })
})

describe('events service', () => {
  it('maps a Spring page and its hasMore flag', async () => {
    apiClient.get.mockResolvedValue({ content: [{ id: 1 }], last: false, number: 0 })
    const page = await getEventsRequest({ from: '2026-10-25T00:00:00Z' })
    expect(apiClient.get.mock.calls[0][0]).toMatch(/^\/api\/events\?.*from=2026-10-25/)
    expect(page).toEqual({ items: [{ id: 1 }], hasMore: true, page: 0 })
  })

  it('tolerates an empty answer', async () => {
    apiClient.get.mockResolvedValue(null)
    expect(await getEventsRequest()).toEqual({ items: [], hasMore: false, page: 0 })
  })

  it('wraps errors keeping the server message', async () => {
    apiClient.get.mockRejectedValue(new Error('Boom'))
    await expect(getEventsRequest()).rejects.toThrow('Boom')
  })

  it('joins and leaves with POST', async () => {
    apiClient.post.mockResolvedValue({ id: 7, myStatus: 'GOING' })
    expect(await joinEventRequest(7)).toEqual({ id: 7, myStatus: 'GOING' })
    expect(apiClient.post).toHaveBeenCalledWith('/api/events/7/join', {})
    await leaveEventRequest(7)
    expect(apiClient.post).toHaveBeenCalledWith('/api/events/7/leave', {})
  })

  it('sends where she came from (T69a) only when there is one', async () => {
    apiClient.get.mockResolvedValue({ id: 'e 1' })
    await getEventRequest('e 1', { origin: 'HOME' })
    expect(apiClient.get).toHaveBeenLastCalledWith('/api/events/e%201?origin=HOME')
    await getEventRequest('e 1')
    expect(apiClient.get).toHaveBeenLastCalledWith('/api/events/e%201')
    apiClient.post.mockResolvedValue({ id: 7 })
    await joinEventRequest(7, 'MAP')
    expect(apiClient.post).toHaveBeenLastCalledWith('/api/events/7/join?origin=MAP', {})
    await maybeEventRequest(7, 'LINK')
    expect(apiClient.post).toHaveBeenLastCalledWith('/api/events/7/maybe?origin=LINK', {})
    await leaveEventRequest(7, 'OTHER')
    expect(apiClient.post).toHaveBeenLastCalledWith('/api/events/7/leave?origin=OTHER', {})
  })

  it('tells the server she shared, and never fails for her (T69a)', async () => {
    apiClient.post.mockRejectedValue(new Error('Boom'))
    await expect(eventSharedRequest('e-1', 'WHATSAPP')).resolves.toBeUndefined()
    expect(apiClient.post).toHaveBeenLastCalledWith('/api/events/e-1/shared?channel=WHATSAPP', {})
  })

  it('asks for the attendees of a status', async () => {
    apiClient.get.mockResolvedValue({ content: [], last: true, number: 0 })
    await getEventAttendeesRequest(7, { status: 'WAITLIST' })
    expect(apiClient.get.mock.calls[0][0]).toMatch(/^\/api\/events\/7\/attendees\?.*status=WAITLIST/)
  })
})

describe('map search by bounding box', () => {
  const bounds = { minLat: 40, maxLat: 41, minLng: -4, maxLng: -3 }

  it('adds the four corners to the query only when given', () => {
    const params = buildEventsQuery({ bounds })
    expect(params.get('minLat')).toBe('40')
    expect(params.get('maxLat')).toBe('41')
    expect(params.get('minLng')).toBe('-4')
    expect(params.get('maxLng')).toBe('-3')
    expect(buildEventsQuery({}).has('minLat')).toBe(false)
  })

  it('clamps a zoomed-out map to the world, which is all the API accepts', () => {
    expect(toBounds({ south: -95, west: -200, north: 91, east: 230.123456789 })).toEqual({
      minLat: -90, maxLat: 90, minLng: -180, maxLng: 180,
    })
    expect(toBounds({ south: 40.123456789, west: -3.987654321, north: 41, east: -3 }).minLat).toBe(40.12346)
  })

  it('asks for the capped first page with the list filters and returns the total of the area', async () => {
    apiClient.get.mockResolvedValue({ content: [{ id: 1 }], totalElements: 77 })
    const result = await getEventsInBoundsRequest(bounds, { type: 'RACE', mine: true })
    const url = apiClient.get.mock.calls.at(-1)[0]
    expect(url).toMatch(/^\/api\/events\?/)
    const params = new URLSearchParams(url.split('?')[1])
    expect(params.get('size')).toBe('50')
    expect(params.get('page')).toBe('0')
    expect(params.get('type')).toBe('RACE')
    expect(params.get('attending')).toBe('me')
    expect(params.get('minLng')).toBe('-4')
    expect(result).toEqual({ items: [{ id: 1 }], total: 77 })
  })

  it('falls back to the number of items when the answer has no total', async () => {
    apiClient.get.mockResolvedValue({ content: [{ id: 1 }, { id: 2 }] })
    expect((await getEventsInBoundsRequest(bounds)).total).toBe(2)
  })
})

describe('chat and calendar (T21)', () => {
  it('asks for the chat of the event by its public id', async () => {
    apiClient.get.mockResolvedValue({ conversationId: 'c1', canWrite: true, readOnlyReason: null })
    expect(await getEventChatRequest('e 1')).toEqual({ conversationId: 'c1', canWrite: true, readOnlyReason: null })
    expect(apiClient.get).toHaveBeenLastCalledWith('/api/events/e%201/chat')
  })

  it('keeps the message of the server when the chat is not available', async () => {
    apiClient.get.mockRejectedValue(new Error('Chat no encontrado'))
    await expect(getEventChatRequest('e1')).rejects.toThrow('Chat no encontrado')
  })

  it('downloads the calendar file as text', async () => {
    apiClient.get.mockResolvedValue('BEGIN:VCALENDAR\r\n')
    expect(await getEventCalendarRequest('e1')).toBe('BEGIN:VCALENDAR\r\n')
    expect(apiClient.get).toHaveBeenLastCalledWith('/api/events/e1.ics', { headers: { Accept: 'text/calendar' } })
  })
})

// T127: the screens tell a request without an answer from a server reply, through the service's own error
describe('service errors keep the connection code (T127)', () => {
  it('a request without an answer keeps NETWORK_ERROR or TIMEOUT', async () => {
    apiClient.get.mockRejectedValueOnce(Object.assign(new TypeError('Failed to fetch'), { code: 'NETWORK_ERROR' }))
    await expect(getEventRequest('e1')).rejects.toMatchObject({ code: 'NETWORK_ERROR' })
    apiClient.get.mockRejectedValueOnce(Object.assign(new Error('Request timeout'), { code: 'TIMEOUT' }))
    await expect(getEventsRequest({})).rejects.toMatchObject({ code: 'TIMEOUT' })
  })

  it('a server reply keeps only its text', async () => {
    apiClient.get.mockRejectedValueOnce(Object.assign(new Error('La quedada no existe'), { status: 404 }))
    const error = await getEventRequest('e1').catch((e) => e)
    expect(error.message).toBe('La quedada no existe')
    expect(error.code).toBeUndefined()
  })
})

