import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../features/auth/hooks/useAuth.js', () => ({ useAuth: vi.fn() }))
vi.mock('../../features/events/hooks/useEvent.js', () => ({ useEvent: vi.fn() }))
vi.mock('../../features/events/hooks/useEventAttendance.js', () => ({
  useEventAttendance: () => ({ pending: false, join: vi.fn(), leave: vi.fn() }),
}))
vi.mock('../../features/events/services/events.service.js', () => ({
  getEventAttendeesRequest: vi.fn(),
  cancelEventRequest: vi.fn(),
  publishEventRequest: vi.fn(),
  getEventChatRequest: vi.fn(),
  getEventCalendarRequest: vi.fn(),
}))
vi.mock('../../features/events/components/EventMap.jsx', () => ({ default: () => <div data-testid="map" /> }))

import { useAuth } from '../../features/auth/hooks/useAuth.js'
import { useEvent } from '../../features/events/hooks/useEvent.js'
import { cancelEventRequest, getEventAttendeesRequest, publishEventRequest } from '../../features/events/services/events.service.js'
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

describe('EventDetail (T29m)', () => {
  it('shows her own waitlist position and the public count, with no waitlist request (D-038.4)', async () => {
    renderPage({ myStatus: 'WAITLIST', myWaitlistPosition: 51, waitlistCount: 60 })
    expect(await screen.findByText('Eres la 51.ª en la lista de espera')).toBeInTheDocument()
    expect(screen.getByText(/60 en lista de espera/)).toBeInTheDocument()
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
    expect(getEventAttendeesRequest).not.toHaveBeenCalledWith(expect.anything(), expect.objectContaining({ status: 'WAITLIST' }))
  })

  it('shows no position to someone who is not waiting', async () => {
    renderPage({ myStatus: 'GOING', waitlistCount: 2 })
    expect(screen.queryByText(/Eres la .*lista de espera/)).not.toBeInTheDocument()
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

  it('has the title in the header and a single main button', async () => {
    renderPage()
    expect(screen.getByRole('heading', { level: 1, name: 'Trail nocturno' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Apuntarme' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Chat de la quedada' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Añadir al calendario' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Compartir la quedada' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Cómo llegar/ })).toHaveAttribute('href', expect.stringContaining('40.4,-3.7'))
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('shows chat only when she is going and puts all the metadata in one line', async () => {
    renderPage({ myStatus: 'GOING' })
    expect(screen.getByRole('button', { name: 'Chat de la quedada' })).toBeInTheDocument()
    expect(screen.getByText(/·.*3\/10/)).toBeInTheDocument()
    expect(screen.queryByText(/Intermedio/)).not.toBeInTheDocument() // D-045: a cached API may still send level
    await waitFor(() => expect(getEventAttendeesRequest).toHaveBeenCalled())
  })

  it('shows the organizer as a label, not as a disabled button', async () => {
    renderPage({ organizerUsername: 'ana', myStatus: 'GOING', canEdit: true }, 'ana')
    expect(screen.getByText('Eres la organizadora')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /organizadora/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Apuntarme' })).not.toBeInTheDocument()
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

  it('with only the zone (T61) says the point comes when joining and offers no directions', async () => {
    renderPage({ approxRadiusM: 500, meetingPointName: null, city: 'Vigo' })
    expect(await screen.findByText('El punto exacto se ve al apuntarte')).toBeInTheDocument()
    expect(screen.getByTestId('map')).toBeInTheDocument()
    expect(screen.queryByText('Cómo llegar')).not.toBeInTheDocument()
  })

  it('with the exact point offers directions and no zone notice', async () => {
    renderPage({ meetingPointName: 'Fuente', city: 'Vigo' })
    expect(await screen.findByText('Cómo llegar')).toBeInTheDocument()
    expect(screen.queryByText('El punto exacto se ve al apuntarte')).not.toBeInTheDocument()
  })

  it('lists the attendees as stacked avatars with "Ver todas"', async () => {
    renderPage()
    expect(await screen.findByRole('button', { name: /Ver todas las asistentes/ })).toBeInTheDocument()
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
})
