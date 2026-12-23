import { render, screen, within } from '@testing-library/react'
import { useEffect } from 'react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('./EventsMapView.jsx', () => ({
  default: function FakeMap({ events, onBoundsChange, framing }) {
    useEffect(() => {
      onBoundsChange({ minLat: 40, maxLat: 41, minLng: -4, maxLng: -3 })
    }, [onBoundsChange])
    return (
      <>
        <ul aria-label="Chinchetas">{events.map((e) => <li key={e.id}>{e.title}</li>)}</ul>
        <output aria-label="Encuadre">{framing === undefined ? 'pendiente' : JSON.stringify(framing)}</output>
      </>
    )
  },
}))
vi.mock('../../auth/hooks/useAuth.js', () => ({ useAuth: () => ({ currentUser: { username: 'ana' } }) }))
vi.mock('../hooks/useHomeArea.js', () => ({ useHomeArea: vi.fn() }))
vi.mock('../services/events.service.js', async (importOriginal) => ({
  ...(await importOriginal()),
  getEventsInBoundsRequest: vi.fn(),
}))

import EventsMapSection from './EventsMapSection.jsx'
import { getEventsInBoundsRequest } from '../services/events.service.js'
import { useHomeArea } from '../hooks/useHomeArea.js'
import { FRAME_MAX_ZOOM, HOME_ZOOM } from '../utils/mapFraming.js'

const FILTERS = { type: 'RACE' }
const ev = (id, extra = {}) => ({
  id, title: `Quedada ${id}`, type: 'MEETUP', startsAt: '2999-12-02T18:30:00Z', timezone: 'Europe/Madrid',
  capacity: 12, attendeeCount: 3, organizerUsername: 'irene', latitude: 40.4, longitude: -3.7, ...extra,
})

function renderSection() {
  return render(<MemoryRouter><EventsMapSection filters={FILTERS} /></MemoryRouter>)
}

const pinsShown = () => within(screen.getByRole('list', { name: 'Chinchetas' })).queryAllByRole('listitem').map((li) => li.textContent)
const framing = () => screen.getByLabelText('Encuadre').textContent

beforeEach(() => {
  getEventsInBoundsRequest.mockReset()
  useHomeArea.mockReset().mockReturnValue(null)
})

describe('EventsMapSection', () => {
  it('searches the visible area with the list filters and draws a pin per event with coordinates', async () => {
    getEventsInBoundsRequest.mockResolvedValue({ items: [ev(1), ev(2), ev(3, { latitude: null, longitude: null })], total: 3 })
    renderSection()
    expect(await screen.findByRole('list', { name: 'Quedadas del mapa' })).toBeInTheDocument()
    expect(pinsShown()).toEqual(['Quedada 1', 'Quedada 2'])
    expect(getEventsInBoundsRequest).toHaveBeenCalledWith({ minLat: 40, maxLat: 41, minLng: -4, maxLng: -3 }, FILTERS)
  })

  it('lists under the map the same events as its pins', async () => {
    getEventsInBoundsRequest.mockResolvedValue({ items: [ev(1), ev(2), ev(3, { latitude: null, longitude: null })], total: 3 })
    renderSection()
    const list = await screen.findByRole('list', { name: 'Quedadas del mapa' })
    const titles = within(list).getAllByRole('heading').map((h) => h.textContent)
    expect(titles).toEqual(pinsShown())
    expect(screen.queryByText(/quedadas en esta zona/)).not.toBeInTheDocument()
  })

  it('frames the map once on the events of the first answer', async () => {
    getEventsInBoundsRequest.mockResolvedValue({ items: [ev(1, { latitude: 42.2, longitude: -8.7 }), ev(2, { latitude: 42.3, longitude: -8.6 })], total: 2 })
    useHomeArea.mockReturnValue({ latitude: 40.4, longitude: -3.7 })
    renderSection()
    expect(framing()).toBe('pendiente')
    await screen.findByRole('list', { name: 'Quedadas del mapa' })
    expect(JSON.parse(framing())).toEqual({ bounds: [[42.2, -8.7], [42.3, -8.6]], maxZoom: FRAME_MAX_ZOOM })
  })

  it('without events, frames her zone, or keeps Spain without one', async () => {
    getEventsInBoundsRequest.mockResolvedValue({ items: [], total: 0 })
    useHomeArea.mockReturnValue({ latitude: 42.2, longitude: -8.7 })
    const { unmount } = renderSection()
    await screen.findByText(/No hay quedadas en esta zona/)
    expect(JSON.parse(framing())).toEqual({ center: [42.2, -8.7], zoom: HOME_ZOOM })
    unmount()

    useHomeArea.mockReturnValue(null)
    renderSection()
    await screen.findByText(/No hay quedadas en esta zona/)
    expect(framing()).toBe('null')
  })

  it('tells her when the area has none', async () => {
    getEventsInBoundsRequest.mockResolvedValue({ items: [], total: 0 })
    renderSection()
    expect(await screen.findByText(/No hay quedadas en esta zona/)).toBeInTheDocument()
  })

  it('asks her to zoom in when the area has more than the cap', async () => {
    const items = Array.from({ length: 50 }, (_, i) => ev(i + 1))
    getEventsInBoundsRequest.mockResolvedValue({ items, total: 120 })
    renderSection()
    expect(await screen.findByText(/Mostrando las 50 primeras de 120/)).toBeInTheDocument()
  })

  it('shows the error with a retry', async () => {
    getEventsInBoundsRequest.mockRejectedValueOnce(Object.assign(new Error('Petición no válida'), { status: 400 }))
    renderSection()
    expect(await screen.findByText('Petición no válida')).toBeInTheDocument()
    getEventsInBoundsRequest.mockResolvedValueOnce({ items: [ev(1)], total: 1 })
    screen.getByRole('button', { name: 'Reintentar' }).click()
    expect(await screen.findByRole('list', { name: 'Quedadas del mapa' })).toBeInTheDocument()
    expect(pinsShown()).toEqual(['Quedada 1'])
  })

  it('without network shows the connection notice in Spanish, not the browser text (T127)', async () => {
    getEventsInBoundsRequest.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    renderSection()
    expect(await screen.findByText('Revisa tu conexión e inténtalo de nuevo.')).toBeInTheDocument()
    expect(screen.getByText('No se han podido cargar las quedadas')).toBeInTheDocument()
    expect(screen.queryByText('Failed to fetch')).toBeNull()
    getEventsInBoundsRequest.mockResolvedValueOnce({ items: [ev(1)], total: 1 })
    screen.getByRole('button', { name: 'Reintentar' }).click()
    expect(await screen.findByRole('list', { name: 'Quedadas del mapa' })).toBeInTheDocument()
  })
})
