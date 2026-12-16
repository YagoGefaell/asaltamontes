import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../events/services/places.service.js', () => ({ zoneAt: vi.fn() }))
vi.mock('../services/users.service.js', () => ({ setHomeZoneRequest: vi.fn() }))
vi.mock('../../auth/hooks/useAuth.js', () => ({ useAuth: () => ({ setCurrentUser: vi.fn() }) }))

import { zoneAt } from '../../events/services/places.service.js'
import { setHomeZoneRequest } from '../services/users.service.js'
import FirstStepsCard from './FirstStepsCard.jsx'

const none = { photo: false, bio: false, zone: false, community: false, event: false }

function renderCard(props = {}) {
  return render(
    <MemoryRouter>
      <FirstStepsCard steps={none} onZoneSaved={vi.fn()} onClose={vi.fn()} {...props} />
    </MemoryRouter>,
  )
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

describe('FirstStepsCard (T86a)', () => {
  it('T101: leads to Editar perfil on the photo and the bio, and counts the steps done', () => {
    renderCard({ steps: { ...none, bio: true, zone: true } })
    expect(screen.getByRole('link', { name: /Pon tu foto/ }).getAttribute('href')).toBe('/settings/profile?campo=foto')
    expect(screen.queryByRole('link', { name: /Preséntate en una línea/ })).toBeNull()
    expect(screen.getByText('Preséntate en una línea')).toBeTruthy()
    expect(screen.getByRole('img', { name: '2 de 5 hechos' }).textContent).toBe('2 de 5')
    const rows = screen.getAllByRole('listitem').map((row) => row.textContent)
    expect(rows).toHaveLength(5)
    expect(rows[0]).toMatch(/^Pon tu foto/)
    expect(rows[4]).toMatch(/^Apúntate a una quedada/)
  })

  it('T101: a step done and already seen is not shown, but still counts', () => {
    renderCard({ steps: { ...none, photo: true, zone: true, gone: ['photo'] } })
    expect(screen.queryByText('Pon tu foto')).toBeNull()
    expect(screen.getByText('Pon tu zona')).toBeTruthy()
    expect(screen.getAllByRole('listitem')).toHaveLength(4)
    expect(screen.getByRole('img', { name: '2 de 5 hechos' })).toBeTruthy()
  })

  it('T101: «Preséntate en una línea» opens Editar perfil on the bio; with nothing done, 0 de 5', () => {
    renderCard()
    expect(screen.getByRole('link', { name: /Preséntate en una línea/ }).getAttribute('href')).toBe('/settings/profile?campo=bio')
    expect(screen.getByRole('img', { name: '0 de 5 hechos' })).toBeTruthy()
  })

  it('shows the 3 steps; without a community or an event to suggest, they lead to the lists', () => {
    renderCard()
    expect(screen.getByRole('heading', { name: 'Primeros pasos' })).toBeTruthy()
    expect(screen.getByText('Pon tu zona')).toBeTruthy()
    expect(screen.getByRole('link', { name: /Únete a una comunidad/ }).getAttribute('href')).toBe('/communities')
    expect(screen.getByRole('link', { name: /Apúntate a una quedada/ }).getAttribute('href')).toBe('/events')
  })

  it('leads to the community and the event it is given', () => {
    renderCard({ community: { name: 'Asaltamontes Vigo', slug: 'asaltamontes-vigo' }, event: { id: 'e9' } })
    expect(screen.getByRole('link', { name: /Únete a Asaltamontes Vigo/ }).getAttribute('href')).toBe('/communities/asaltamontes-vigo')
    expect(screen.getByRole('link', { name: /Apúntate a una quedada/ }).getAttribute('href')).toBe('/events/e9')
  })

  it('a done step is ticked and leads nowhere', () => {
    renderCard({ steps: { ...none, zone: true, community: true }, community: { name: 'Trail Vigo', slug: 'trail-vigo' } })
    expect(screen.getAllByRole('img', { name: 'Hecho' })).toHaveLength(2)
    expect(screen.queryByRole('button', { name: 'Usar mi ubicación' })).toBeNull()
    expect(screen.queryByRole('link', { name: /Únete/ })).toBeNull()
    expect(screen.getByText('Únete a una comunidad')).toBeTruthy()
    expect(screen.getByRole('link', { name: /Apúntate a una quedada/ })).toBeTruthy()
  })

  it('«Usar mi ubicación» saves the city and its centre and ticks the step', async () => {
    stubGeolocation((ok) => ok({ coords: { latitude: 42.236871, longitude: -8.712449 } }))
    const zone = { city: 'Vigo', latitude: 42.24, longitude: -8.71 }
    zoneAt.mockResolvedValue(zone)
    setHomeZoneRequest.mockResolvedValue({ homeZone: zone })
    const onZoneSaved = vi.fn()
    renderCard({ onZoneSaved })
    fireEvent.click(screen.getByRole('button', { name: 'Usar mi ubicación' }))
    await waitFor(() => expect(onZoneSaved).toHaveBeenCalledTimes(1))
    expect(setHomeZoneRequest).toHaveBeenCalledWith(zone)
  })

  it('a denied permission is said in the card, and the step stays to do', async () => {
    stubGeolocation((_ok, fail) => fail({ code: 1 }))
    const onZoneSaved = vi.fn()
    renderCard({ onZoneSaved })
    fireEvent.click(screen.getByRole('button', { name: 'Usar mi ubicación' }))
    expect((await screen.findByRole('alert')).textContent).toMatch(/denegado el permiso/)
    expect(onZoneSaved).not.toHaveBeenCalled()
  })

  it('without geolocation, the zone step leads to Editar perfil', () => {
    renderCard()
    expect(screen.getByRole('link', { name: /Pon tu zona/ }).getAttribute('href')).toBe('/settings/profile')
  })

  it('the cross closes it', () => {
    const onClose = vi.fn()
    renderCard({ onClose })
    fireEvent.click(screen.getByRole('button', { name: 'Cerrar primeros pasos' }))
    expect(onClose).toHaveBeenCalledTimes(1)
  })
})
