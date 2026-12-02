import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/places.service.js', () => ({ zoneAt: vi.fn() }))
vi.mock('../../users/services/users.service.js', () => ({ setHomeZoneRequest: vi.fn() }))
vi.mock('../../auth/hooks/useAuth.js', () => ({ useAuth: () => ({ currentUser: { username: 'ana' }, setCurrentUser }) }))
vi.mock('./EventCard.jsx', () => ({ default: ({ event, variant }) => <article data-testid="card" data-variant={variant}>{event.title}</article> }))

import { zoneAt } from '../services/places.service.js'
import { setHomeZoneRequest } from '../../users/services/users.service.js'
import UpcomingNearStrip from './UpcomingNearStrip.jsx'

const setCurrentUser = vi.fn()
const events = [{ id: 'e1', title: 'Rodaje' }, { id: 'e2', title: 'Trail' }]

const reload = vi.fn()
function renderStrip(props) {
  return render(<MemoryRouter><UpcomingNearStrip reload={reload} {...props} /></MemoryRouter>)
}

function stubGeolocation(impl) {
  vi.stubGlobal('isSecureContext', true)
  Object.defineProperty(window.navigator, 'geolocation', { configurable: true, value: { getCurrentPosition: vi.fn(impl) } })
}

beforeEach(() => vi.clearAllMocks())
afterEach(() => {
  vi.unstubAllGlobals()
  delete window.navigator.geolocation
})

describe('UpcomingNearStrip (T59b)', () => {
  it('shows the events as compact cards, soonest first as they come', async () => {
    renderStrip({ events, hasZone: true })
    expect(await screen.findByRole('heading', { name: 'Próximas cerca de ti' })).toBeTruthy()
    const cards = screen.getAllByTestId('card')
    expect(cards.map((c) => c.textContent)).toEqual(['Rodaje', 'Trail'])
    expect(cards[0].dataset.variant).toBe('compact')
    expect(screen.queryByText(/Ve las quedadas de tu zona/)).toBeNull()
  })

  it('without a zone, one line; «Usar mi ubicación» saves the city and its centre, not the GPS position', async () => {
    stubGeolocation((ok) => ok({ coords: { latitude: 43.009912, longitude: -7.555931 } }))
    const zone = { city: 'Lugo', latitude: 43.01, longitude: -7.55 }
    zoneAt.mockResolvedValue(zone)
    setHomeZoneRequest.mockResolvedValue({ city: 'Lugo', homeZone: zone })
    renderStrip({ events: [], hasZone: false })

    fireEvent.click(await screen.findByRole('button', { name: 'Usar mi ubicación' }))

    await waitFor(() => expect(reload).toHaveBeenCalled())
    expect(setHomeZoneRequest).toHaveBeenCalledWith(zone)
    expect(setCurrentUser).toHaveBeenCalled()
  })

  it('explains it when she denies the location', async () => {
    stubGeolocation((_ok, fail) => fail({ code: 1 }))
    renderStrip({ events: [], hasZone: false })
    fireEvent.click(await screen.findByRole('button', { name: 'Usar mi ubicación' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Has denegado el permiso de ubicación')
    expect(setHomeZoneRequest).not.toHaveBeenCalled()
  })

  it('without geolocation, links to «Tu zona» in Editar perfil', async () => {
    renderStrip({ events: [], hasZone: false })
    expect(await screen.findByRole('link', { name: 'Elegir mi zona' })).toHaveAttribute('href', '/settings/profile')
  })
})
