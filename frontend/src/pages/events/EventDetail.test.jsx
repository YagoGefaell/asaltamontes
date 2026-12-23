import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: vi.fn() }))
vi.mock('../../features/events/hooks/useEvent.js', () => ({ useEvent: vi.fn() }))
vi.mock('../../features/events/hooks/useEventAttendance.js', () => ({
  useEventAttendance: () => ({ pending: false, join: vi.fn(), leave: vi.fn(), maybe: vi.fn() }),
}))
vi.mock('../../features/events/services/events.service.js', () => ({
  getEventAttendeesRequest: vi.fn(),
  cancelEventRequest: vi.fn(),
  cancelSeriesRequest: vi.fn(),
  joinSeriesRequest: vi.fn(),
  leaveSeriesRequest: vi.fn(),
  leaveEventRequest: vi.fn(),
  staySeriesRequest: vi.fn(),
  publishEventRequest: vi.fn(),
  getEventChatRequest: vi.fn(),
  getEventCalendarRequest: vi.fn(),
  getEventRequest: vi.fn(),
  markMyAttendanceRequest: vi.fn(),
  markAttendanceRequest: vi.fn(),
  setEventHostRequest: vi.fn(),
}))
vi.mock('../../features/events/components/EventMap.jsx', () => ({ default: () => <div data-testid="map" /> }))

import { useAuth } from '../../features/auth/hooks/useAuth.js'
import { useEvent } from '../../features/events/hooks/useEvent.js'
import {
  cancelEventRequest, cancelSeriesRequest, getEventAttendeesRequest, joinSeriesRequest, leaveSeriesRequest, publishEventRequest, setEventHostRequest,
} from '../../features/events/services/events.service.js'
import EventDetail from './EventDetail.jsx'

const event = {
  id: 'e-1', title: 'Trail nocturno', type: 'TRAIL', level: 'INTERMEDIATE', startsAt: '2099-11-07T17:00:00Z',
  timezone: 'Europe/Madrid', attendeeCount: 3, capacity: 10, status: 'OPEN', myStatus: null, imageUrl: null,
  latitude: 40.4, longitude: -3.7, organizerUsername: 'otra', organizerFullName: 'Otra', canEdit: false,
}

const setEvent = vi.fn()

function renderPage(overrides = {}, username = 'ana') {
  useAuth.mockReturnValue({ currentUser: { username } })
  useEvent.mockReturnValue({ event: { ...event, ...overrides }, setEvent, loading: false, error: null, refetch: vi.fn() })
  return render(
    <MemoryRouter initialEntries={['/events/e-1']}>
      <Routes><Route path="events/:id" element={<EventDetail />} /></Routes>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  getEventAttendeesRequest.mockResolvedValue({
    items: [{ username: 'u1', fullName: 'Uno' }, { username: 'u2', fullName: 'Dos' }], hasMore: false, page: 0,
  })
})

describe('EventDetail origin (T69a)', () => {
  it('asks for the event with the origin of the link, or OTHER without one', () => {
    renderPage()
    expect(useEvent).toHaveBeenLastCalledWith('e-1', { origin: 'OTHER' })
    cleanup()
    useEvent.mockClear()
    render(
      <MemoryRouter initialEntries={[{ pathname: '/events/e-1', state: { origin: 'MAP' } }]}>
        <Routes><Route path="events/:id" element={<EventDetail />} /></Routes>
      </MemoryRouter>,
    )
    expect(useEvent).toHaveBeenLastCalledWith('e-1', { origin: 'MAP' })
  })
})

describe('EventDetail (T29m)', () => {
  it('shows her own waitlist position and the public count, with no waitlist request (D-038.4)', async () => {
    renderPage({ myStatus: 'WAITLIST', myWaitlistPosition: 51, waitlistCount: 60 })
    expect(await screen.findByText('En espera · 51.ª')).toBeInTheDocument()
    expect(screen.getByText(/60 en lista de espera/)).toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    expect(getEventAttendeesRequest).not.toHaveBeenCalledWith(expect.anything(), expect.objectContaining({ status: 'WAITLIST' }))
  })

  it('shows no position to someone who is not waiting', async () => {
    renderPage({ myStatus: 'GOING', waitlistCount: 2 })
    expect(screen.queryByText(/En espera/)).not.toBeInTheDocument()
    expect(screen.getByText('Ya vas')).toBeInTheDocument()
    expect(screen.getByText(/2 en lista de espera/)).toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('labels the event «En curso» while it is in progress (BUG-128)', async () => {
    renderPage({ inProgress: true, endsAt: '2026-11-13T14:00:00Z', timezone: 'Europe/Madrid' })
    expect(screen.getByRole('status')).toHaveTextContent(/^En curso · termina a las \d\d:\d\d/)
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('has no «En curso» label before it starts', async () => {
    renderPage({ inProgress: false })
    expect(screen.queryByText('En curso')).not.toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('has the title in the header, «Voy» and «Puede que sí» in the bar below (UX-18, A-4)', async () => {
    renderPage()
    expect(screen.getByRole('heading', { level: 1, name: 'Trail nocturno' })).toBeInTheDocument()
    const bar = screen.getByRole('group', { name: 'Apuntarse' })
    expect(within(bar).getByRole('button', { name: 'Voy' })).toBeInTheDocument()
    expect(within(bar).getByRole('button', { name: 'Puede que sí' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Chat de la quedada' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Añadir al calendario' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Compartir la quedada' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Cómo llegar/ })).toHaveAttribute('href', expect.stringContaining('40.4,-3.7'))
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('shows chat only when she is going, and who goes with the places', async () => {
    renderPage({ myStatus: 'GOING', maybeCount: 2 })
    expect(screen.getByRole('button', { name: 'Chat de la quedada' })).toBeInTheDocument()
    // No «Van X de Y»: the avatars and «Ver todas» say it (Yago, T80c review)
    expect(screen.queryByText(/Van 3/)).not.toBeInTheDocument()
    expect(screen.getByText('2 puede que sí')).toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('says what a runner needs at a glance: distance, level, terrain, pace and «Nadie se queda atrás» (A-1)', async () => {
    renderPage({
      level: 'BEGINNER', terrain: 'ROAD', distanceKm: 7, paceMinSPerKm: 420, paceMaxSPerKm: 450, noOneLeftBehind: true,
      durationMin: 50, hostedByCommunity: true, communityName: 'Asaltamontes Vigo', communitySlug: 'vigo', communityVerified: true,
    })
    const facts = screen.getByRole('list', { name: 'Cómo es' })
    expect(within(facts).getByText('7 km')).toBeInTheDocument()
    expect(within(facts).getByText('Principiante')).toBeInTheDocument()
    expect(within(facts).getByText('Asfalto')).toBeInTheDocument()
    expect(within(facts).getByText('7:00–7:30')).toBeInTheDocument()
    expect(screen.getByText('Nadie se queda atrás')).toBeInTheDocument()
    expect(screen.getByText(/· unos 50 min/)).toBeInTheDocument()
    expect(screen.getByText(/Quedada de/)).toHaveTextContent('Quedada de Asaltamontes Vigo')
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('has no action bar for the organizer', async () => {
    renderPage({ organizerUsername: 'ana', canEdit: true }, 'ana')
    expect(screen.queryByRole('group', { name: 'Apuntarse' })).not.toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('says when only the members of its community can see it (T61, D-056)', async () => {
    renderPage({ visibility: 'COMMUNITY', communityName: 'Trail Madrid', communitySlug: 'trail-madrid' })
    expect(screen.getByText('Solo miembros de Trail Madrid')).toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('says when only her followers can see it (T94)', async () => {
    renderPage({ visibility: 'FOLLOWERS' })
    expect(screen.getByText('Solo seguidoras')).toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('says when only her friends can see it (T72)', async () => {
    renderPage({ visibility: 'FRIENDS' })
    expect(screen.getByText('Solo amigas')).toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('once celebrated, says how many went instead of «puede que sí», and asks her if she went (T79b)', async () => {
    renderPage({ myStatus: 'GOING', maybeCount: 2, celebratedAt: '2099-11-07T20:00:00Z', attendanceOpen: true, attendedCount: 4, myAttended: null })
    expect(screen.getByText('4 fueron')).toBeInTheDocument()
    expect(screen.queryByText('2 puede que sí')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Sí, fui' })).toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('has no such label on a public event', async () => {
    renderPage({ visibility: 'PUBLIC', communityName: 'Trail Madrid', communitySlug: 'trail-madrid' })
    expect(screen.queryByText(/Solo miembros/)).not.toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('shows the organizer as a label, not as a disabled button', async () => {
    renderPage({ organizerUsername: 'ana', myStatus: 'GOING', canEdit: true }, 'ana')
    expect(screen.getByText('· Organizas')).toBeInTheDocument()
    expect(screen.queryByText('Eres la organizadora')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /organizadora/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Voy' })).not.toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('shows a cover only when the event has an image', async () => {
    const { container, unmount } = renderPage()
    expect(container.querySelector('.event-detail__cover')).toBeNull()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    unmount()
    const second = renderPage({ imageUrl: '/media/e.jpg' })
    expect(second.container.querySelector('.event-detail__cover')).toHaveAttribute('src', '/media/e.jpg')
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('puts the action row below the map', async () => {
    renderPage()
    const map = await screen.findByTestId('map')
    const actions = screen.getByRole('group', { name: 'Acciones de la quedada' })
    expect(map.compareDocumentPosition(actions) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('lists the attendees as stacked avatars with "Ver todas"', async () => {
    renderPage()
    const button = await screen.findByRole('button', { name: /Ver todas las asistentes/ })
    // issue 469: the count stays in the aria-label, not on screen
    expect(button).toHaveTextContent(/^Ver todas$/)
  })

  describe('«Cargar más» in the attendee list (BUG-195)', () => {
    const person = (n) => ({ username: `u${n}`, fullName: `Persona ${n}` })
    const rows = () => screen.getAllByRole('listitem').filter((li) => li.classList.contains('event-detail__attendee-row'))
    const pageOf = (items, hasMore, page) => ({ items, hasMore, page })

    async function openList() {
      fireEvent.click(await screen.findByRole('button', { name: /Ver todas las asistentes/ }))
      await screen.findByText('Persona 1')
    }

    it('drops a page asked for before the list was reloaded', async () => {
      let resolveOld
      getEventAttendeesRequest
        .mockResolvedValueOnce(pageOf([person(1), person(2)], true, 0))
        .mockReturnValueOnce(new Promise((resolve) => { resolveOld = resolve }))
        .mockResolvedValueOnce(pageOf([person(0), person(1), person(2)], true, 0))
      const view = renderPage({ attendeeCount: 4 })
      await openList()
      fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
      // She joins meanwhile: the list reloads from the first page
      useEvent.mockReturnValue({ event: { ...event, attendeeCount: 5, myStatus: 'GOING' }, setEvent, loading: false, error: null, refetch: vi.fn() })
      view.rerender(
        <MemoryRouter initialEntries={['/events/e-1']}>
          <Routes><Route path="events/:id" element={<EventDetail />} /></Routes>
        </MemoryRouter>,
      )
      await screen.findByText('Persona 0')
      resolveOld(pageOf([person(3)], false, 1))
      await waitFor(() => expect(screen.getByRole('button', { name: 'Cargar más' })).toBeEnabled())
      expect(screen.queryByText('Persona 3')).not.toBeInTheDocument()
      expect(rows()).toHaveLength(3)
    })

    it('shows each person once when the pages overlap', async () => {
      getEventAttendeesRequest
        .mockResolvedValueOnce(pageOf([person(1), person(2)], true, 0))
        .mockResolvedValueOnce(pageOf([person(2), person(3)], false, 1))
      renderPage()
      await openList()
      fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
      await screen.findByText('Persona 3')
      expect(rows()).toHaveLength(3)
    })

    it('offers «Reintentar» when a page fails, and loads it on retry', async () => {
      getEventAttendeesRequest
        .mockResolvedValueOnce(pageOf([person(1), person(2)], true, 0))
        .mockRejectedValueOnce(new Error('offline'))
        .mockResolvedValueOnce(pageOf([person(3)], false, 1))
      renderPage()
      await openList()
      fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
      const retry = await screen.findByRole('button', { name: 'Reintentar' })
      expect(screen.getByText('No se han podido cargar más.')).toBeInTheDocument()
      fireEvent.click(retry)
      await screen.findByText('Persona 3')
      expect(getEventAttendeesRequest).toHaveBeenLastCalledWith('e-1', { status: 'GOING', page: 1 })
      expect(screen.queryByRole('button', { name: 'Reintentar' })).not.toBeInTheDocument()
      expect(screen.queryByText('No se han podido cargar más.')).not.toBeInTheDocument()
    })
  })

  describe('first event without fear (T87, D-067.1)', () => {
    it('shows the host with her mark, and nothing without one', async () => {
      renderPage({ hostUsername: 'u2', hostFullName: 'Dos', hostPictureUrl: null })
      const host = screen.getByRole('link', { name: /Dos/ })
      expect(host).toHaveAttribute('href', '/users/u2')
      expect(host.closest('p')).toHaveTextContent('Anfitriona')
      await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
      cleanup()
      renderPage()
      expect(screen.queryByText('Anfitriona')).not.toBeInTheDocument()
      await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    })

    it('has «Qué saber» with the photo of the point, what to bring, the stop and where they regroup', async () => {
      renderPage({
        meetingPointPhotoUrl: 'https://cdn/p.jpg', whatToBring: 'Agua y frontal', hasStop: true, stopNote: 'Café al final',
        regroupPoint: 'En cada cruce',
      })
      const know = screen.getByRole('region', { name: 'Qué saber' })
      expect(within(know).getByRole('img', { name: 'Foto del punto de encuentro' })).toHaveAttribute('src', 'https://cdn/p.jpg')
      expect(know).toHaveTextContent('Qué llevarAgua y frontal')
      expect(know).toHaveTextContent('ParadaCafé al final')
      expect(know).toHaveTextContent('Dónde se reagrupaEn cada cruce')
      await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    })

    it('has no «Qué saber» when there is nothing to tell, and a stop without a note says so', async () => {
      renderPage()
      expect(screen.queryByRole('region', { name: 'Qué saber' })).not.toBeInTheDocument()
      cleanup()
      renderPage({ hasStop: true })
      expect(screen.getByRole('region', { name: 'Qué saber' })).toHaveTextContent('Sí, hay parada')
      await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    })

    it('highlights «Bienvenidas principiantes» only for the beginner level', async () => {
      renderPage({ level: 'BEGINNER' })
      expect(screen.getByText('Bienvenidas principiantes')).toBeInTheDocument()
      cleanup()
      renderPage()
      expect(screen.queryByText('Bienvenidas principiantes')).not.toBeInTheDocument()
      await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    })

    it('marks a first event in the list, with no host menu for whoever cannot edit it', async () => {
      getEventAttendeesRequest.mockResolvedValue({
        items: [{ username: 'u1', fullName: 'Uno', firstTime: true }, { username: 'u2', fullName: 'Dos', firstTime: false }],
        hasMore: false, page: 0,
      })
      renderPage()
      fireEvent.click(await screen.findByRole('button', { name: /Ver todas las asistentes/ }))
      const rows = [(await screen.findByText('Uno')).closest('li'), screen.getByText('Dos').closest('li')]
      expect(rows[0]).toHaveTextContent('Primera quedada')
      expect(rows[1]).not.toHaveTextContent('Primera quedada')
      expect(screen.queryByRole('button', { name: /Opciones de/ })).not.toBeInTheDocument()
    })

    it('lets the organizer choose the host from the list, and take her away', async () => {
      const withHost = { ...event, organizerUsername: 'ana', canEdit: true, hostUsername: 'u2', hostFullName: 'Dos' }
      setEventHostRequest.mockResolvedValue(withHost)
      renderPage({ organizerUsername: 'ana', canEdit: true })
      fireEvent.click(await screen.findByRole('button', { name: /Ver todas las asistentes/ }))
      fireEvent.click(await screen.findByRole('button', { name: 'Opciones de Dos' }))
      fireEvent.click(screen.getByRole('menuitem', { name: 'Hacer anfitriona' }))
      await waitFor(() => expect(setEventHostRequest).toHaveBeenCalledWith('e-1', 'u2'))
      await waitFor(() => expect(setEvent).toHaveBeenCalledWith(withHost))
      cleanup()
      renderPage({ organizerUsername: 'ana', canEdit: true, hostUsername: 'u2', hostFullName: 'Dos' })
      fireEvent.click(await screen.findByRole('button', { name: /Ver todas las asistentes/ }))
      fireEvent.click(await screen.findByRole('button', { name: 'Opciones de Dos' }))
      fireEvent.click(screen.getByRole('menuitem', { name: 'Quitar como anfitriona' }))
      await waitFor(() => expect(setEventHostRequest).toHaveBeenCalledWith('e-1', null))
    })

    it('says where choosing the host failed', async () => {
      setEventHostRequest.mockRejectedValue(new Error('Solo puede ser anfitriona alguien que va a la quedada'))
      renderPage({ organizerUsername: 'ana', canEdit: true })
      fireEvent.click(await screen.findByRole('button', { name: /Ver todas las asistentes/ }))
      fireEvent.click(await screen.findByRole('button', { name: 'Opciones de Uno' }))
      fireEvent.click(screen.getByRole('menuitem', { name: 'Hacer anfitriona' }))
      expect(await screen.findByText('Solo puede ser anfitriona alguien que va a la quedada')).toBeInTheDocument()
    })

    it('has no host menu once it is over', async () => {
      renderPage({ organizerUsername: 'ana', canEdit: true, status: 'FINISHED' })
      fireEvent.click(await screen.findByRole('button', { name: /Ver todas las asistentes/ }))
      await screen.findByText('Uno')
      expect(screen.queryByRole('button', { name: /Opciones de/ })).not.toBeInTheDocument()
    })
  })

  describe('draft (T57b)', () => {
    const draft = { organizerUsername: 'ana', canEdit: true, status: 'DRAFT' }

    it('says it is a draft and publishes it', async () => {
      const published = { ...event, ...draft, status: 'SCHEDULED' }
      publishEventRequest.mockResolvedValue(published)
      renderPage(draft)
      expect(screen.getByText(/Borrador: aún no está publicada/)).toBeInTheDocument()
      fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
      await waitFor(() => expect(publishEventRequest).toHaveBeenCalledWith('e-1'))
      await waitFor(() => expect(setEvent).toHaveBeenCalledWith(published))
    })

    it('shows what is missing when it cannot be published yet', async () => {
      publishEventRequest.mockRejectedValue(new Error('Falta: punto en el mapa, terreno'))
      renderPage(draft)
      fireEvent.click(screen.getByRole('button', { name: 'Publicar' }))
      expect(await screen.findByText('Falta: punto en el mapa, terreno')).toBeInTheDocument()
      expect(setEvent).not.toHaveBeenCalled()
    })

    it('shows nothing of the kind on a published event', () => {
      renderPage({ organizerUsername: 'ana', canEdit: true, status: 'SCHEDULED' })
      expect(screen.queryByText(/Borrador/)).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Publicar' })).not.toBeInTheDocument()
    })
  })

  describe('cancel (BUG-123)', () => {
    const mine = { organizerUsername: 'ana', canEdit: true, status: 'SCHEDULED' }

    it('cancels from the ⋯ menu after confirming, with the reason', async () => {
      const cancelled = { ...event, ...mine, status: 'CANCELLED', cancelReason: 'Lluvia' }
      cancelEventRequest.mockResolvedValue(cancelled)
      renderPage(mine)
      fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
      fireEvent.click(screen.getByRole('menuitem', { name: 'Cancelar quedada' }))
      expect(cancelEventRequest).not.toHaveBeenCalled()
      fireEvent.change(screen.getByLabelText('Motivo (opcional)'), { target: { value: 'Lluvia' } })
      fireEvent.click(screen.getByRole('button', { name: 'Cancelar quedada' }))
      await waitFor(() => expect(cancelEventRequest).toHaveBeenCalledWith('e-1', 'Lluvia'))
      await waitFor(() => expect(setEvent).toHaveBeenCalledWith(cancelled))
    })

    it('keeps the sheet open with the error when cancelling fails', async () => {
      cancelEventRequest.mockRejectedValue(new Error('No se ha podido cancelar'))
      renderPage(mine)
      fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
      fireEvent.click(screen.getByRole('menuitem', { name: 'Cancelar quedada' }))
      fireEvent.click(screen.getByRole('button', { name: 'Cancelar quedada' }))
      expect(await screen.findByText('No se ha podido cancelar')).toBeInTheDocument()
      expect(setEvent).not.toHaveBeenCalled()
    })

    it.each([
      ['she cannot edit', { canEdit: false }],
      ['already cancelled', { ...mine, status: 'CANCELLED' }],
      ['already finished', { ...mine, status: 'FINISHED' }],
    ])('does not offer it when %s', async (_name, overrides) => {
      renderPage(overrides)
      expect(screen.queryByRole('button', { name: 'Cancelar quedada' })).not.toBeInTheDocument()
      expect(screen.queryByRole('menuitem', { name: 'Cancelar quedada' })).not.toBeInTheDocument()
      await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    })
  })

  describe('series (T80b)', () => {
    const series = { id: 's-1', frequency: 'WEEKLY', dayOfWeek: 'TUESDAY', time: '19:00:00', active: true, member: false, edited: false }
    const occurrence = { status: 'SCHEDULED', series }

    it('says it repeats and joins all of them, leaving «Voy» for this one', async () => {
      const joined = { ...event, ...occurrence, myStatus: 'GOING', series: { ...series, member: true } }
      joinSeriesRequest.mockResolvedValue(joined)
      renderPage(occurrence)
      expect(screen.getByText('Se repite cada martes')).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Voy' })).toBeInTheDocument()
      fireEvent.click(screen.getByRole('button', { name: 'Apuntarme a todas' }))
      await waitFor(() => expect(joinSeriesRequest).toHaveBeenCalledWith('e-1'))
      await waitFor(() => expect(setEvent).toHaveBeenCalledWith(joined))
    })

    it('a member reads «Vas a todas» and can leave the series', async () => {
      leaveSeriesRequest.mockResolvedValue({ ...event, ...occurrence })
      renderPage({ ...occurrence, myStatus: 'GOING', series: { ...series, member: true } })
      expect(screen.getByText('Se repite cada martes · Vas a todas')).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Apuntarme a todas' })).not.toBeInTheDocument()
      fireEvent.click(screen.getByRole('button', { name: 'Salir de la serie' }))
      await waitFor(() => expect(leaveSeriesRequest).toHaveBeenCalledWith('e-1'))
    })

    it('says nothing once the series ended, nor offers it to the organizer', async () => {
      renderPage({ ...occurrence, series: { ...series, active: false } })
      expect(screen.queryByText(/Se repite/)).not.toBeInTheDocument()
      cleanup()
      renderPage({ ...occurrence, organizerUsername: 'ana' })
      expect(screen.getByText('Se repite cada martes')).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Apuntarme a todas' })).not.toBeInTheDocument()
      await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    })

    it('the organizer cancels the whole series from the ⋯ menu after confirming', async () => {
      const cancelled = { ...event, ...occurrence, organizerUsername: 'ana', canEdit: true, status: 'CANCELLED', series: { ...series, active: false } }
      cancelSeriesRequest.mockResolvedValue(cancelled)
      renderPage({ ...occurrence, organizerUsername: 'ana', canEdit: true })
      fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
      fireEvent.click(screen.getByRole('menuitem', { name: 'Cancelar la serie' }))
      fireEvent.click(screen.getByRole('button', { name: 'Cancelar la serie' }))
      await waitFor(() => expect(cancelSeriesRequest).toHaveBeenCalledWith('e-1', ''))
      expect(cancelEventRequest).not.toHaveBeenCalled()
      await waitFor(() => expect(setEvent).toHaveBeenCalledWith(cancelled))
    })

    it('a single event has no series to cancel', async () => {
      renderPage({ organizerUsername: 'ana', canEdit: true, status: 'SCHEDULED' })
      fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
      expect(screen.queryByRole('menuitem', { name: 'Cancelar la serie' })).not.toBeInTheDocument()
      await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    })
  })

  describe('edit (review of #309)', () => {
    const mine = { organizerUsername: 'ana', canEdit: true, status: 'SCHEDULED' }

    it('offers Editar inside the ⋯ menu and not as a separate pencil button', async () => {
      renderPage(mine)
      expect(screen.queryByRole('button', { name: 'Editar quedada' })).not.toBeInTheDocument()
      fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
      expect(screen.getByRole('menuitem', { name: 'Editar quedada' })).toBeInTheDocument()
      expect(screen.getByRole('menuitem', { name: 'Cancelar quedada' })).toBeInTheDocument()
      await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    })

    it('does not offer Editar when cancelled or without permission', async () => {
      renderPage({ ...mine, status: 'CANCELLED' })
      expect(screen.queryByRole('menuitem', { name: 'Editar quedada' })).not.toBeInTheDocument()
      await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    })
  })

  describe('«Duplicar» (T64b)', () => {
    function renderWithEditor(overrides) {
      useAuth.mockReturnValue({ currentUser: { username: 'ana' } })
      useEvent.mockReturnValue({ event: { ...event, ...overrides }, setEvent, loading: false, error: null, refetch: vi.fn() })
      render(
        <MemoryRouter initialEntries={['/events/e-1']}>
          <Routes>
            <Route path="events/:id" element={<EventDetail />} />
            <Route path="events/new" element={<Search />} />
          </Routes>
        </MemoryRouter>,
      )
    }
    function Search() {
      return <p>crear {useLocation().search}</p>
    }

    it('the organizer duplicates it from the ⋯ menu, also once it is cancelled or finished', async () => {
      for (const status of ['SCHEDULED', 'CANCELLED', 'FINISHED']) {
        renderWithEditor({ organizerUsername: 'ana', canEdit: true, status })
        fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
        fireEvent.click(screen.getByRole('menuitem', { name: 'Duplicar' }))
        expect(await screen.findByText('crear ?duplicate=e-1')).toBeInTheDocument()
        cleanup()
      }
    })

    it('is only for the organizer', async () => {
      renderPage({ organizerUsername: 'otra', canEdit: true, status: 'SCHEDULED' })
      fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
      expect(screen.queryByRole('menuitem', { name: 'Duplicar' })).not.toBeInTheDocument()
      await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    })
  })
})

describe('EventDetail title, date and count (T124)', () => {
  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
    delete HTMLElement.prototype.scrollWidth
    delete HTMLElement.prototype.clientWidth
  })

  function widths(scroll, client) {
    Object.defineProperty(HTMLElement.prototype, 'scrollWidth', { configurable: true, get: () => scroll })
    Object.defineProperty(HTMLElement.prototype, 'clientWidth', { configurable: true, get: () => client })
  }

  const long = 'Una quedada con un título tan largo que no cabe'

  it('shows the title once, as the page heading below the header, not in the header', async () => {
    widths(200, 300)
    renderPage({ title: long })
    expect(screen.getAllByText(long)).toHaveLength(1)
    expect(screen.getByRole('heading', { level: 1, name: long })).toBeInTheDocument()
    expect(document.querySelector('.page-header h1')).toBeNull()
    expect(screen.queryByRole('button', { name: long })).not.toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('opens a cut title whole and folds it again', async () => {
    widths(500, 300)
    renderPage({ title: long })
    const toggle = screen.getByRole('button', { name: long })
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
    expect(screen.getByRole('heading', { level: 1, name: long })).toContainElement(toggle)
    fireEvent.click(toggle)
    expect(toggle).toHaveAttribute('aria-expanded', 'true')
    expect(document.querySelector('.event-detail__title--open')).not.toBeNull()
    fireEvent.click(toggle)
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
    expect(document.querySelector('.event-detail__title--open')).toBeNull()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('offers to open the title only while the width cuts it', async () => {
    let observed
    vi.stubGlobal('ResizeObserver', class {
      constructor(callback) { observed = callback }
      observe() {}
      disconnect() {}
    })
    let client = 600
    Object.defineProperty(HTMLElement.prototype, 'scrollWidth', { configurable: true, get: () => 500 })
    Object.defineProperty(HTMLElement.prototype, 'clientWidth', { configurable: true, get: () => client })
    renderPage({ title: long })
    expect(screen.queryByRole('button', { name: long })).not.toBeInTheDocument()
    client = 300
    act(() => observed())
    expect(screen.getByRole('button', { name: long })).toBeInTheDocument()
    client = 600
    act(() => observed())
    expect(screen.queryByRole('button', { name: long })).not.toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('says «Mañana» in orange for tomorrow, and nothing in orange a week ahead or once past', async () => {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date('2026-12-01T09:00:00Z'))
    renderPage({ startsAt: '2026-12-02T08:30:00Z' })
    expect(document.querySelector('.event-hero__soon')).toHaveTextContent('Mañana')
    cleanup()
    renderPage({ startsAt: '2026-12-10T08:30:00Z' })
    expect(document.querySelector('.event-hero__soon')).toBeNull()
    cleanup()
    renderPage({ startsAt: '2026-11-20T08:30:00Z', status: 'FINISHED' })
    expect(document.querySelector('.event-hero__soon')).toBeNull()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('does not say «0 fueron», and keeps «1 fue» and «3 fueron»', async () => {
    renderPage({ status: 'FINISHED', attendedCount: 0 })
    expect(screen.queryByText(/fueron/)).not.toBeInTheDocument()
    cleanup()
    renderPage({ status: 'FINISHED', attendedCount: 1 })
    expect(screen.getByText('1 fue')).toBeInTheDocument()
    cleanup()
    renderPage({ status: 'FINISHED', attendedCount: 3 })
    expect(screen.getByText('3 fueron')).toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('says «Entreno» when no community organizes it, «Entreno de comunidad» when one does', async () => {
    renderPage({ type: 'TRAINING', hostedByCommunity: false })
    expect(screen.getByText('Entreno')).toBeInTheDocument()
    cleanup()
    renderPage({ type: 'TRAINING', hostedByCommunity: true, communityName: 'Trail Madrid', communitySlug: 'trail-madrid' })
    expect(screen.getByText('Entreno de comunidad')).toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })
})

describe('EventDetail right after publishing (T64a, UX-8)', () => {
  const published = { ...event, status: 'SCHEDULED', visibility: 'PUBLIC', organizerUsername: 'ana', canEdit: true }

  function renderAfterPublish(state) {
    useAuth.mockReturnValue({ currentUser: { username: 'ana' } })
    useEvent.mockReturnValue({ event: published, setEvent, loading: false, error: null, refetch: vi.fn() })
    return render(
      <MemoryRouter initialEntries={[{ pathname: '/events/e-1', state }]}>
        <Routes><Route path="events/:id" element={<EventDetail />} /></Routes>
      </MemoryRouter>,
    )
  }

  it('shows the final card and «Compartir por WhatsApp» with the public link, without a pop-up', async () => {
    renderAfterPublish({ published: true })
    const panel = screen.getByRole('region', { name: 'Publicada' })
    expect(within(panel).getByRole('heading', { name: 'Trail nocturno' })).toBeInTheDocument()
    const whatsapp = within(panel).getByRole('link', { name: 'Compartir por WhatsApp' })
    expect(whatsapp.getAttribute('href')).toBe(
      `https://wa.me/?text=${encodeURIComponent(`Trail nocturno ${window.location.origin}/q/e-1`)}`,
    )
    expect(within(panel).getByRole('button', { name: 'Copiar enlace' })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('only the first time: opening the event again shows it plain', async () => {
    renderAfterPublish(null)
    expect(screen.queryByRole('region', { name: 'Publicada' })).not.toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })
})

describe('EventDetail without network (T127)', () => {
  const failWith = (state) => {
    useAuth.mockReturnValue({ currentUser: { username: 'ana' } })
    const refetch = vi.fn()
    useEvent.mockReturnValue({ event: null, setEvent, loading: false, refetch, ...state })
    render(
      <MemoryRouter initialEntries={['/events/e-1']}>
        <Routes>
          <Route path="events/:id" element={<EventDetail />} />
          <Route path="events" element={<p>Lista de quedadas</p>} />
        </Routes>
      </MemoryRouter>,
    )
    return refetch
  }

  it('says so in Spanish, retries and keeps «Ver quedadas»', () => {
    const refetch = failWith({ error: 'Failed to fetch', offline: true })
    expect(screen.getByText('No se ha podido cargar la quedada')).toBeInTheDocument()
    expect(screen.getByText('Revisa tu conexión e inténtalo de nuevo.')).toBeInTheDocument()
    expect(screen.queryByText('Failed to fetch')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(refetch).toHaveBeenCalled()
    fireEvent.click(screen.getByRole('button', { name: 'Ver quedadas' }))
    expect(screen.getByText('Lista de quedadas')).toBeInTheDocument()
  })

  it('a 404 keeps the server text, with no connection notice', () => {
    failWith({ error: 'La quedada no existe', offline: false })
    expect(screen.getByText('La quedada no existe')).toBeInTheDocument()
    expect(screen.queryByText('Revisa tu conexión e inténtalo de nuevo.')).toBeNull()
  })
})

