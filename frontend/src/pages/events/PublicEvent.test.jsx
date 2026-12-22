import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const auth = vi.hoisted(() => ({ value: { isAuthenticated: false, checkingAuth: false, currentUser: null } }))
vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: () => auth.value }))
vi.mock('../../features/events/services/publicEvents.service.js', () => ({ getPublicEventRequest: vi.fn() }))

import { getPublicEventRequest } from '../../features/events/services/publicEvents.service.js'
import PublicEvent from './PublicEvent.jsx'

const ID = '01a18240-696f-77af-af2f-ba9d6b6e5e6b'
const event = {
  id: ID, title: 'Rodaje por Castrelos', type: 'MEETUP', startsAt: '2099-03-07T08:30:00Z', timezone: 'Europe/Madrid',
  city: 'Vigo', distanceKm: 8, level: 'ALL', terrain: 'MIXED', noOneLeftBehind: false, capacity: 12, attendeeCount: 6,
  communityName: null, communitySlug: null,
}

// T69a: the event knows she came from a shared link
function SignedIn() {
  return <p>ficha con sesión desde {useLocation().state?.origin}</p>
}

function renderAt() {
  return render(
    <MemoryRouter initialEntries={[`/quedada/${ID}`]}>
      <Routes>
        <Route path="/quedada/:id" element={<PublicEvent />} />
        <Route path="/events/:id" element={<SignedIn />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('PublicEvent (T60b)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    auth.value = { isAuthenticated: false, checkingAuth: false, currentUser: null }
  })

  it('shows the card without faces, only the city, and «Voy» leads to signing up', async () => {
    getPublicEventRequest.mockResolvedValue(event)
    renderAt()
    expect(await screen.findByText('Rodaje por Castrelos')).toBeInTheDocument()
    expect(screen.getByText('Vigo')).toBeInTheDocument()
    expect(screen.getByText(/6 de 12/)).toBeInTheDocument()
    expect(screen.queryByRole('img')).toBeNull()
    expect(screen.getByRole('link', { name: 'Voy' })).toHaveAttribute('href', `/register?evento=${ID}`)
    expect(screen.getByRole('link', { name: 'Ya tengo cuenta' })).toHaveAttribute('href', '/login')
    expect(screen.queryByRole('link', { name: /Rodaje por Castrelos/ })).toBeNull() // the card is not a link here
  })

  it('names an official community that signs it', async () => {
    getPublicEventRequest.mockResolvedValue({ ...event, communityName: 'Trail Vigo', communitySlug: 'trail-vigo' })
    renderAt()
    expect(await screen.findByText('Trail Vigo')).toBeInTheDocument()
  })

  it('says it is not available when it is not public (404)', async () => {
    getPublicEventRequest.mockRejectedValue(Object.assign(new Error('Evento no encontrado'), { status: 404 }))
    renderAt()
    expect(await screen.findByText('Esta quedada no está disponible')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ir a Asaltamontes Female' })).toHaveAttribute('href', '/access')
    expect(screen.queryByRole('button', { name: 'Reintentar' })).toBeNull()
  })

  it('T122: a network failure is a connection notice, not «no disponible»', async () => {
    getPublicEventRequest.mockRejectedValue(new TypeError('Failed to fetch'))
    renderAt()
    expect(await screen.findByText('No se ha podido cargar la quedada')).toBeInTheDocument()
    expect(screen.getByText('Revisa tu conexión e inténtalo de nuevo.')).toBeInTheDocument()
    expect(screen.queryByText(/no está disponible/)).toBeNull()
  })

  it('T122: a server error does not say it is not available either', async () => {
    getPublicEventRequest.mockRejectedValue(Object.assign(new Error('Error del servidor'), { status: 503 }))
    renderAt()
    expect(await screen.findByText('No se ha podido cargar la quedada')).toBeInTheDocument()
    expect(screen.getByText('Inténtalo de nuevo en un rato.')).toBeInTheDocument()
    expect(screen.queryByText(/no está disponible/)).toBeNull()
  })

  it('T122: «Reintentar» asks again without reloading and shows the event', async () => {
    getPublicEventRequest
      .mockRejectedValueOnce(Object.assign(new Error('timeout'), { code: 'TIMEOUT' }))
      .mockResolvedValueOnce(event)
    renderAt()
    fireEvent.click(await screen.findByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('Rodaje por Castrelos')).toBeInTheDocument()
    expect(getPublicEventRequest).toHaveBeenCalledTimes(2)
  })

  it('with a session, goes straight to the event', () => {
    auth.value = { isAuthenticated: true, checkingAuth: false, currentUser: { username: 'ana' } }
    renderAt()
    expect(screen.getByText('ficha con sesión desde LINK')).toBeInTheDocument()
    expect(getPublicEventRequest).not.toHaveBeenCalled()
  })
})
