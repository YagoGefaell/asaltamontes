import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/events.service.js', () => ({ getEventsRequest: vi.fn() }))
vi.mock('../../auth/hooks/useAuth.js', () => ({ useAuth: () => ({ currentUser: { username: 'ana' } }) }))

import EventsCalendar from './EventsCalendar.jsx'
import { getEventsRequest } from '../services/events.service.js'
import { bucketByDay, buildMonthGrid, madridDayKey, shiftDayKey } from '../utils/calendar.js'
import i18n from '../../../i18n/index.js'

const ev = (id, startsAt, title = `Quedada ${id}`) => ({ id, title, type: 'MEETUP', startsAt, timezone: 'Europe/Madrid', attendeeCount: 0 })
const NOW = new Date('2026-11-19T10:00:00Z')

function renderCalendar(props = {}) {
  return render(<MemoryRouter><EventsCalendar now={NOW} {...props} /></MemoryRouter>)
}

describe('calendar helpers', () => {
  it('builds Monday-first weeks', () => {
    const weeks = buildMonthGrid({ year: 2026, month: 10 }) // november 2026 starts on a Sunday
    expect(weeks[0][6]).toMatchObject({ key: '2026-11-01', inMonth: true })
    expect(weeks[0][0].inMonth).toBe(false)
    expect(weeks.every((w) => w.length === 7)).toBe(true)
  })

  it('decides the day in Madrid', () => {
    expect(madridDayKey('2026-11-19T23:30:00Z')).toBe('2026-11-20')
    expect(Object.keys(bucketByDay([ev('a', '2026-11-19T23:30:00Z')]))).toEqual(['2026-11-20'])
  })

  it('moves a day key by calendar days, across months and the change of hour', () => {
    expect(shiftDayKey('2026-11-30', 1)).toBe('2026-12-01')
    expect(shiftDayKey('2026-03-28', 1)).toBe('2026-03-29')
    expect(shiftDayKey('2026-12-31', 1)).toBe('2027-01-01')
  })
})

describe('EventsCalendar', () => {
  beforeEach(() => {
    getEventsRequest.mockReset()
  })

  it('puts dots on the right days, marks today and opens on the next day with events', async () => {
    getEventsRequest.mockResolvedValue({
      items: [ev('a', '2026-11-21T08:00:00Z'), ev('b', '2026-11-21T10:00:00Z'), ev('c', '2026-11-25T08:00:00Z')],
      hasMore: false,
      page: 0,
    })
    renderCalendar()
    await waitFor(() => expect(screen.getByTestId('dots-2026-11-21')).toHaveAttribute('data-count', '2'))
    expect(screen.getByTestId('dots-2026-11-25')).toHaveAttribute('data-count', '1')
    expect(screen.getByTestId('dots-2026-11-22')).toHaveAttribute('data-count', '0')
    expect(screen.getByRole('button', { name: /19 de noviembre/ })).toHaveAttribute('aria-current', 'date')
    // T56a: days gone by are dimmed history; today and later are not
    expect(screen.getByRole('button', { name: /18 de noviembre/ })).toHaveClass('events-calendar__day--past')
    expect(screen.getByRole('button', { name: /19 de noviembre/ })).not.toHaveClass('events-calendar__day--past')
    // today is empty: the next day with events (21) is selected
    expect(screen.getByText('sábado, 21 de noviembre')).toHaveClass('events-calendar__day-title')
    expect(screen.getByText('Quedada a')).toBeInTheDocument()
    expect(screen.getByText('Quedada b')).toBeInTheDocument()
    expect(screen.queryByText('Quedada c')).not.toBeInTheDocument()
  })

  it('shows the events of the tapped day', async () => {
    getEventsRequest.mockResolvedValue({ items: [ev('a', '2026-11-21T08:00:00Z'), ev('c', '2026-11-25T08:00:00Z')], hasMore: false, page: 0 })
    renderCalendar()
    await screen.findByText('Quedada a')
    fireEvent.click(screen.getByRole('button', { name: /25 de noviembre/ }))
    expect(screen.getByText('Quedada c')).toBeInTheDocument()
    expect(screen.queryByText('Quedada a')).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /23 de noviembre/ }))
    expect(screen.getByText(/No hay quedadas este día\./)).toBeInTheDocument()
  })

  it('says «Hoy» and «Mañana» before the day title, and nothing on other days (Yago, PR 463)', async () => {
    getEventsRequest.mockResolvedValue({ items: [ev('a', '2026-11-20T08:00:00Z'), ev('c', '2026-11-25T08:00:00Z')], hasMore: false, page: 0 })
    renderCalendar()
    await screen.findByText('Quedada a')
    const title = () => document.querySelector('.events-calendar__day-title').textContent
    expect(title()).toBe('Mañana · viernes, 20 de noviembre')
    fireEvent.click(screen.getByRole('button', { name: /19 de noviembre/ }))
    expect(title()).toBe('Hoy · jueves, 19 de noviembre')
    fireEvent.click(screen.getByRole('button', { name: /25 de noviembre/ }))
    expect(title()).toBe('miércoles, 25 de noviembre')
  })

  it('speaks English when the interface is in English (T131)', async () => {
    i18n.changeLanguage('en')
    getEventsRequest.mockResolvedValue({ items: [ev('a', '2026-11-20T08:00:00Z')], hasMore: false, page: 0 })
    renderCalendar()
    await screen.findByText('Quedada a')
    expect(document.querySelector('.events-calendar__day-title').textContent).toMatch(/^Tomorrow · Friday,? 20 November$/)
    expect(screen.getAllByRole('columnheader').map((cell) => cell.textContent).join('')).toBe('MTWTFSS')
    expect(screen.getByText('No one going yet')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Next month' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /20 November, 1 meetup/ })).toBeInTheDocument()
  })

  it('an empty day links to creating one, unless it has gone by (T86b)', async () => {
    getEventsRequest.mockResolvedValue({ items: [ev('a', '2026-11-21T08:00:00Z')], hasMore: false, page: 0 })
    renderCalendar()
    await screen.findByText('Quedada a')

    fireEvent.click(screen.getByRole('button', { name: /23 de noviembre/ }))
    expect(screen.getByText(/No hay quedadas este día\./)).toHaveTextContent('No hay quedadas este día. Crea una')
    expect(screen.getByRole('link', { name: 'Crea una' })).toHaveAttribute('href', '/events/new')

    fireEvent.click(screen.getByRole('button', { name: /18 de noviembre/ }))
    expect(screen.getByText(/No hay quedadas este día\./)).toHaveTextContent(/^No hay quedadas este día\.$/)
    expect(screen.queryByRole('link', { name: /Crea/ })).not.toBeInTheDocument()
  })

  it('a month with no events asks for the first one, as one line with no icon (T86b)', async () => {
    getEventsRequest.mockResolvedValue({ items: [], hasMore: false, page: 0 })
    renderCalendar()

    const note = await screen.findByText(/Aún no hay quedadas este mes\./)
    expect(note).toHaveTextContent('Aún no hay quedadas este mes. Crea la primera')
    expect(note.querySelector('svg')).toBeNull()
    expect(screen.getByRole('link', { name: 'Crea la primera' })).toHaveAttribute('href', '/events/new')
  })

  it('shows every event and hers in turquoise, first, with a legend (T56b)', async () => {
    getEventsRequest.mockResolvedValue({
      items: [
        { ...ev('a', '2026-11-21T08:00:00Z'), organizerUsername: 'otra' },
        { ...ev('b', '2026-11-21T10:00:00Z'), organizerUsername: 'otra', myStatus: 'GOING' },
        { ...ev('c', '2026-11-25T08:00:00Z'), organizerUsername: 'ana' },
        { ...ev('d', '2026-11-26T08:00:00Z'), organizerUsername: 'otra', myStatus: null },
      ],
      hasMore: false,
      page: 0,
    })
    renderCalendar()
    await waitFor(() => expect(screen.getByTestId('dots-2026-11-21')).toHaveAttribute('data-count', '2'))
    expect(getEventsRequest).toHaveBeenCalledWith(expect.objectContaining({ mine: false }))
    const busy = screen.getByTestId('dots-2026-11-21')
    expect(busy).toHaveAttribute('data-mine', '1')
    expect(busy.querySelectorAll('i')[0]).toHaveClass('events-calendar__dot--mine')
    expect(busy.querySelectorAll('i')[1]).not.toHaveClass('events-calendar__dot--mine')
    expect(screen.getByTestId('dots-2026-11-25')).toHaveAttribute('data-mine', '1')
    expect(screen.getByTestId('dots-2026-11-26')).toHaveAttribute('data-mine', '0')
    expect(screen.getByRole('button', { name: /21 de noviembre, 2 quedadas, una tuya/ })).toBeInTheDocument()
    expect(screen.getByText('Las tuyas')).toBeInTheDocument()
  })

  it('changes month with the arrows and asks for that month', async () => {
    getEventsRequest.mockImplementation(async ({ from }) => ({
      items: from.startsWith('2026-11-30') ? [ev('d', '2026-12-03T08:00:00Z')] : [],
      hasMore: false,
      page: 0,
    }))
    renderCalendar()
    await waitFor(() => expect(getEventsRequest).toHaveBeenCalled())
    fireEvent.click(screen.getByRole('button', { name: 'Mes siguiente' }))
    expect(screen.getByRole('heading', { level: 2 })).toHaveTextContent('Diciembre de 2026')
    await waitFor(() => expect(screen.getByTestId('dots-2026-12-03')).toHaveAttribute('data-count', '1'))
    expect(screen.getByText('Quedada d')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Mes anterior' }))
    expect(screen.getByRole('heading', { level: 2 })).toHaveTextContent('Noviembre de 2026')
  })

  it('swipes between months and follows pagination until the month is complete', async () => {
    getEventsRequest
      .mockResolvedValueOnce({ items: [ev('a', '2026-11-21T08:00:00Z')], hasMore: true, page: 0 })
      .mockResolvedValue({ items: [ev('b', '2026-11-22T08:00:00Z')], hasMore: false, page: 1 })
    renderCalendar()
    await waitFor(() => expect(screen.getByTestId('dots-2026-11-22')).toHaveAttribute('data-count', '1'))
    expect(getEventsRequest.mock.calls[1][0]).toMatchObject({ page: 1 })
    const grid = screen.getByRole('grid')
    fireEvent.touchStart(grid, { touches: [{ clientX: 200 }] })
    fireEvent.touchEnd(grid, { changedTouches: [{ clientX: 80 }] })
    expect(screen.getByRole('heading', { level: 2 })).toHaveTextContent('Diciembre de 2026')
  })

  it('without network shows the connection notice and asks for the month again (T127)', async () => {
    getEventsRequest.mockRejectedValueOnce(Object.assign(new Error('No internet connection'), { code: 'NETWORK_ERROR' }))
    renderCalendar()
    expect(await screen.findByText('No se han podido cargar las quedadas')).toBeInTheDocument()
    expect(screen.getByText('Revisa tu conexión e inténtalo de nuevo.')).toBeInTheDocument()
    expect(screen.queryByText('No internet connection')).toBeNull()
    getEventsRequest.mockResolvedValueOnce({ items: [ev('a', '2026-11-21T08:00:00Z', 'Subida al Galiñeiro')], hasMore: false, page: 0 })
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('Subida al Galiñeiro')).toBeInTheDocument()
  })

  it('a server error keeps its text and no connection notice (T127)', async () => {
    getEventsRequest.mockRejectedValueOnce(Object.assign(new Error('Fechas no válidas'), { status: 400 }))
    renderCalendar()
    expect(await screen.findByText('Fechas no válidas')).toBeInTheDocument()
    expect(screen.queryByText('Revisa tu conexión e inténtalo de nuevo.')).toBeNull()
  })
})
