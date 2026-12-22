import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../auth/hooks/useAuth.js', () => ({ useAuth: vi.fn() }))
vi.mock('../services/events.service.js', () => ({ joinEventRequest: vi.fn(), leaveEventRequest: vi.fn(), maybeEventRequest: vi.fn() }))

import { useAuth } from '../../auth/hooks/useAuth.js'
import { joinEventRequest } from '../services/events.service.js'
import EventCard from './EventCard.jsx'

const base = {
  id: 'e-9', title: 'Escaleras + trote', type: 'MEETUP', startsAt: '2999-12-02T18:30:00Z', timezone: 'Europe/Madrid',
  meetingPointName: 'Castrelos', distanceKm: 5, elevationGainM: null, capacity: 12, attendeeCount: 6,
  communityName: 'Asaltamontes Vigo', communityVerified: true, hostedByCommunity: true, organizerUsername: 'irene',
  level: 'ALL', terrain: 'MIXED', paceMinSPerKm: 390, paceMaxSPerKm: 420, noOneLeftBehind: true, myStatus: null,
  attendeePreview: [
    { username: 'lucia', fullName: 'Lucía Pérez', avatar: { thumb: '/media/a/thumb.jpg' } },
    { username: 'irene', fullName: 'Irene', avatar: null },
  ],
}

const card = (event, props = {}) => render(<MemoryRouter><EventCard event={{ ...base, ...event }} {...props} /></MemoryRouter>)

beforeEach(() => {
  vi.clearAllMocks()
  useAuth.mockReturnValue({ currentUser: { username: 'ana' } })
})

describe('EventCard (T58b, UX-1)', () => {
  it('links to the detail with the title, the place and who signs it', () => {
    card()
    expect(screen.getByRole('link')).toHaveAttribute('href', '/events/e-9')
    expect(screen.getByText('Escaleras + trote')).toBeInTheDocument()
    expect(screen.getByText('Castrelos')).toBeInTheDocument()
    expect(screen.getByText('Asaltamontes Vigo')).toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'Comunidad verificada' })).toBeInTheDocument()
  })

  it('an event of her own says «Quedada de» and her name, taken from who goes', () => {
    card({ hostedByCommunity: false })
    expect(screen.getByText('Irene')).toBeInTheDocument()
    expect(screen.queryByText('Asaltamontes Vigo')).not.toBeInTheDocument()
  })

  it('in the list of what she organizes, no «Quedada de …» and no place: the detail has it (T116, Pf-1)', () => {
    card({ hostedByCommunity: false }, { variant: 'compact', ofOrganizer: true })
    expect(screen.getByText('Escaleras + trote')).toBeInTheDocument()
    expect(screen.queryByText(/Quedada de/)).not.toBeInTheDocument()
    expect(screen.queryByText('Castrelos')).not.toBeInTheDocument()
  })

  it('her name carries the ✓ when her account is verified (T77)', () => {
    const { rerender } = card({ hostedByCommunity: false, organizerVerified: true })
    expect(screen.getByRole('img', { name: 'Verificada' })).toBeInTheDocument()
    rerender(<MemoryRouter><EventCard event={{ ...base, hostedByCommunity: false, organizerVerified: false }} /></MemoryRouter>)
    expect(screen.queryByRole('img', { name: 'Verificada' })).not.toBeInTheDocument()
  })

  it('reads level and terrain as text with an icon, plus distance, pace and «Nadie se queda atrás» (UX-2)', () => {
    const { container } = card()
    expect(screen.getByText('Todos los niveles')).toBeInTheDocument()
    expect(screen.getByText('Mixto')).toBeInTheDocument()
    expect(screen.getByText('5 km')).toBeInTheDocument()
    expect(screen.getByText('6:30–7:00 min/km')).toBeInTheDocument()
    expect(screen.getByText('Nadie se queda atrás')).toBeInTheDocument()
    expect(container.querySelector('.event-chip--level .level-bars--all')).not.toBeNull()
  })

  it('the compact card keeps two chips and leaves out «Nadie se queda atrás»', () => {
    const { container } = card({}, { variant: 'compact' })
    expect(container.querySelectorAll('.event-chip')).toHaveLength(2)
    expect(screen.queryByText('Nadie se queda atrás')).not.toBeInTheDocument()
  })

  it('the compact card leaves the elevation out of the distance so both chips fit (T59b)', () => {
    card({ distanceKm: 11, elevationGainM: 500 }, { variant: 'compact' })
    expect(screen.getByText('11 km')).toBeInTheDocument()
    expect(screen.queryByText(/500 m\+/)).not.toBeInTheDocument()
  })

  it('says who goes with faces: «Lucía y 5 más van · 6 de 12» (UX-4)', () => {
    const { container } = card()
    expect(container.querySelector('.event-card__who')).toHaveTextContent('Lucía y 5 más van · 6 de 12')
    expect(container.querySelector('.event-card__avatars img')).toHaveAttribute('src', '/media/a/thumb.jpg')
  })

  it('without a session only the number, no faces or names, and no button (D-052.4)', () => {
    useAuth.mockReturnValue(null)
    const { container } = card()
    expect(container.querySelector('.event-card__who')).toHaveTextContent('6 de 12 van')
    expect(container.querySelector('.event-card__avatars')).toBeNull()
    expect(screen.queryByText(/Lucía/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('the date block is a calendar page and carries the year only when it is not this one (A-1, BUG-149)', () => {
    const { container, unmount } = card({ startsAt: '2999-03-07T09:00:00Z' })
    expect(container.querySelector('.event-card__month')).toHaveTextContent(/mar/i)
    expect(container.querySelector('.event-card__day')).toHaveTextContent('7')
    expect(container.querySelector('.event-card__weekday')).toBeInTheDocument()
    expect(container.querySelector('.event-card__year')).toHaveTextContent('2999')
    unmount()
    const soon = new Date(Date.now() + 2 * 3600 * 1000).toISOString()
    const { container: c2 } = card({ startsAt: soon })
    // Two hours from now may cross midnight into the next year only on New Year's Eve
    if (new Date(soon).getFullYear() === new Date().getFullYear()) expect(c2.querySelector('.event-card__year')).toBeNull()
  })

  it('«Voy» joins from the card and turns into «Ya vas», even where the list does not listen (UX-1)', async () => {
    joinEventRequest.mockResolvedValue({ ...base, myStatus: 'GOING', attendeeCount: 7 })
    card()
    fireEvent.click(screen.getByRole('button', { name: 'Voy' }))
    expect(await screen.findByRole('button', { name: /Ya vas/ })).toBeInTheDocument()
    await waitFor(() => expect(joinEventRequest).toHaveBeenCalledWith('e-9', undefined))
  })

  it('carries its origin to the event and to «Voy» (T69a)', async () => {
    joinEventRequest.mockResolvedValue({ ...base, myStatus: 'GOING' })
    function Detail() {
      return <p>origen {useLocation().state?.origin}</p>
    }
    render(
      <MemoryRouter>
        <Routes>
          <Route path="/" element={<EventCard event={base} origin="HOME" />} />
          <Route path="/events/:id" element={<Detail />} />
        </Routes>
      </MemoryRouter>,
    )
    fireEvent.click(screen.getByRole('button', { name: 'Voy' }))
    await waitFor(() => expect(joinEventRequest).toHaveBeenCalledWith('e-9', 'HOME'))
    fireEvent.click(screen.getByText('Escaleras + trote'))
    expect(await screen.findByText('origen HOME')).toBeInTheDocument()
  })

  it('gives each state its action: full, waitlist, organizer, draft', () => {
    const { unmount } = card({ attendeeCount: 12 })
    expect(screen.getByRole('button', { name: 'Lista de espera' })).toBeInTheDocument()
    expect(screen.getByText(/completo/)).toBeInTheDocument()
    unmount()
    const r2 = card({ myStatus: 'WAITLIST' })
    expect(screen.getByRole('button', { name: /En lista de espera/ })).toBeInTheDocument()
    r2.unmount()
    useAuth.mockReturnValue({ currentUser: { username: 'irene' } })
    const r3 = card()
    expect(screen.getByText('Organizas')).toBeInTheDocument()
    r3.unmount()
    card({ attendeeCount: 0, attendeePreview: [] }, { draft: true })
    expect(screen.getByText('Borrador')).toBeInTheDocument()
    expect(screen.getByText('Solo la ves tú')).toBeInTheDocument()
  })

  it('in progress: a quiet «● En curso» in the when line, the block stays the date (Yago, PR 463)', () => {
    const { container } = card({ inProgress: true, startsAt: new Date(Date.now() - 600000).toISOString() })
    expect(container.querySelector('.event-card__when')).toHaveTextContent(/^En curso · desde las \d\d:\d\d/)
    expect(container.querySelector('.event-live__dot')).toBeInTheDocument()
    expect(container.querySelector('.event-card__date')).not.toHaveTextContent('Ahora')
    expect(screen.queryByRole('button', { name: 'Voy' })).not.toBeInTheDocument()
  })

  it('over: no action, not even «Ya vas» or «En espera» for whoever went (BUG-231)', () => {
    const past = { finished: true, startsAt: new Date(Date.now() - 86400000).toISOString() }
    const { unmount } = card({ ...past, myStatus: 'GOING' })
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
    unmount()
    card({ ...past, myStatus: 'WAITLIST' })
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('in progress in a day section: the block gives the time, so the line does not repeat it', () => {
    const { container } = card({ inProgress: true, startsAt: new Date(Date.now() - 600000).toISOString() }, { grouped: true })
    expect(container.querySelector('.event-card__when').textContent).not.toMatch(/desde/)
    expect(container.querySelector('.event-card__when')).toHaveTextContent(/^En curso/)
  })

  it('in a day section the block gives the time instead of the day', () => {
    const { container } = card({}, { grouped: true })
    expect(container.querySelector('.event-card__time')).toHaveTextContent(/(19|7):30/)
    expect(container.querySelector('.event-card__day')).toBeNull()
  })
})
