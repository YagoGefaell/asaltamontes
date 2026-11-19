import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../features/events/hooks/useEvents.js', () => ({ useEvents: vi.fn() }))
vi.mock('../../features/events/components/EventsMapSection.jsx', () => ({
  default: ({ filters }) => <div data-testid="map-section">{filters.mine ? 'mine' : 'all'}</div>,
}))

vi.mock('../../features/events/components/EventsCalendar.jsx', () => ({
  default: ({ mine }) => <div data-testid="calendar-section">{mine ? 'mine' : 'all'}</div>,
}))

import Events from './Events.jsx'
import { useEvents } from '../../features/events/hooks/useEvents.js'

const list = { events: [], loading: false, loadingMore: false, hasMore: false, loadMore: vi.fn(), error: null, refetch: vi.fn() }

// Last call of the main list query (the «Anteriores» one carries `to`)
const lastListCall = () => useEvents.mock.calls.filter(([filters]) => !filters.to).at(-1)

function renderPage() {
  useEvents.mockReturnValue(list)
  return render(<MemoryRouter><Events /></MemoryRouter>)
}

describe('Events page day sections', () => {
  it('groups the list under «Ahora» and day headers', () => {
    const inProgress = { id: 'a', title: 'Ruta en marcha', type: 'MEETUP', startsAt: '2026-11-13T06:00:00Z', timezone: 'Europe/Madrid', inProgress: true, attendeeCount: 1 }
    const later = { id: 'b', title: 'Rodaje', type: 'MEETUP', startsAt: '2099-01-02T08:00:00Z', timezone: 'Europe/Madrid', attendeeCount: 0 }
    useEvents.mockReturnValue({ ...list, events: [inProgress, later] })
    render(<MemoryRouter><Events /></MemoryRouter>)
    const headings = screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)
    expect(headings[0]).toBe('Ahora')
    expect(headings).toHaveLength(2)
    expect(screen.getByText('Ruta en marcha')).toBeInTheDocument()
  })
})

describe('Events page views', () => {
  beforeEach(() => {
    sessionStorage.clear()
    useEvents.mockReset()
  })

  it('starts as a list and switches to the map with the same scope', () => {
    renderPage()
    expect(screen.queryByTestId('map-section')).not.toBeInTheDocument()
    expect(screen.getByText('Aún no hay quedadas')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('tab', { name: 'Mías' }))
    fireEvent.click(screen.getByRole('button', { name: 'Ver mapa' }))
    expect(screen.getByTestId('map-section')).toHaveTextContent('mine')
    expect(screen.queryByText('Aún no tienes quedadas')).not.toBeInTheDocument()
    // The list stops searching while the map is showing
    expect(lastListCall()[1]).toBe(false)
  })

  it('the «Todas | Mías» selector changes the query and is remembered in the session', () => {
    renderPage()
    expect(screen.getByRole('tab', { name: 'Todas' })).toHaveAttribute('aria-selected', 'true')
    expect(useEvents).toHaveBeenCalledWith({ mine: false }, true)
    fireEvent.click(screen.getByRole('tab', { name: 'Mías' }))
    expect(lastListCall()).toEqual([{ mine: true }, true])
    expect(screen.getByText('Aún no tienes quedadas')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Crear|Apuntarme/ })).not.toBeInTheDocument()
    cleanup()
    renderPage()
    expect(screen.getByRole('tab', { name: 'Mías' })).toHaveAttribute('aria-selected', 'true')
  })

  it('«Mías» shows what she organizes, goes to and waits for, and the past ones only on demand', () => {
    const mk = (id, title, extra = {}) => ({ id, title, type: 'MEETUP', startsAt: '2099-01-02T08:00:00Z', timezone: 'Europe/Madrid', attendeeCount: 1, ...extra })
    const mineEvents = [mk('o', 'Que organizo'), mk('g', 'A la que voy'), mk('w', 'En lista de espera')]
    const old = mk('p', 'Ya pasada', { startsAt: '2020-01-02T08:00:00Z' })
    useEvents.mockImplementation((filters, enabled) => (filters.to
      ? { ...list, events: enabled ? [old] : [] }
      : { ...list, events: mineEvents }))
    render(<MemoryRouter><Events /></MemoryRouter>)
    fireEvent.click(screen.getByRole('tab', { name: 'Mías' }))
    for (const title of ['Que organizo', 'A la que voy', 'En lista de espera']) expect(screen.getByText(title)).toBeInTheDocument()
    expect(screen.queryByText('Ya pasada')).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Ver anteriores' }))
    expect(screen.getByRole('heading', { name: 'Anteriores' })).toBeInTheDocument()
    expect(screen.getByText('Ya pasada')).toBeInTheDocument()
    expect(useEvents).toHaveBeenCalledWith(expect.objectContaining({ mine: true, from: expect.any(String), to: expect.any(String) }), true)
  })

  it('leaves no trace of the filter sheet', () => {
    renderPage()
    expect(screen.queryByRole('button', { name: /Filtros/ })).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Fechas')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Nivel')).not.toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('creates an event from the + of the header, with no floating button and no search shortcut', () => {
    renderPage()
    expect(screen.getByRole('link', { name: 'Crear quedada' })).toHaveAttribute('href', '/events/new')
    expect(screen.queryByRole('button', { name: 'Crear quedada' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Buscar/ })).not.toBeInTheDocument()
  })

  it('shows the calendar as a third view, with the same scope, and stops the list query', () => {
    renderPage()
    fireEvent.click(screen.getByRole('tab', { name: 'Mías' }))
    fireEvent.click(screen.getByRole('button', { name: 'Ver calendario' }))
    expect(screen.getByTestId('calendar-section')).toHaveTextContent('mine')
    expect(lastListCall()[1]).toBe(false)
    expect(screen.getByRole('button', { name: 'Ver calendario' })).toHaveAttribute('aria-pressed', 'true')
    fireEvent.click(screen.getByRole('button', { name: 'Ver lista' }))
    expect(screen.queryByTestId('calendar-section')).not.toBeInTheDocument()
  })

  it('goes back to the list', () => {
    renderPage()
    fireEvent.click(screen.getByRole('button', { name: 'Ver mapa' }))
    fireEvent.click(screen.getByRole('button', { name: 'Ver lista' }))
    expect(screen.queryByTestId('map-section')).not.toBeInTheDocument()
    expect(lastListCall()[1]).toBe(true)
  })
})
