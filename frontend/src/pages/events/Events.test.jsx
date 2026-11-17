import { fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

vi.mock('../../features/events/hooks/useEvents.js', () => ({ useEvents: vi.fn() }))
vi.mock('../../features/events/components/EventsMapSection.jsx', () => ({
  default: ({ filters }) => <div data-testid="map-section">{filters.type || 'sin tipo'}</div>,
}))

import Events from './Events.jsx'
import { useEvents } from '../../features/events/hooks/useEvents.js'

const list = { events: [], loading: false, loadingMore: false, hasMore: false, loadMore: vi.fn(), error: null, refetch: vi.fn() }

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
  it('starts as a list and switches to the map with the same filters', () => {
    renderPage()
    expect(screen.queryByTestId('map-section')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Ver mapa' })).toBeInTheDocument()
    expect(screen.getByText('Aún no hay quedadas')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Filtros' }))
    fireEvent.change(screen.getByLabelText('Tipo'), { target: { value: 'RACE' } })
    fireEvent.click(screen.getByRole('button', { name: 'Aplicar' }))
    expect(screen.getByRole('button', { name: 'Filtros (1 activos)' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Ver mapa' }))
    expect(screen.getByTestId('map-section')).toHaveTextContent('RACE')
    expect(screen.queryByText('Aún no hay quedadas')).not.toBeInTheDocument()
    // The list stops searching while the map is showing
    expect(useEvents).toHaveBeenLastCalledWith(expect.objectContaining({ type: 'RACE' }), false)
  })

  it('has no chip row; the header filter icon opens the sheet and counts the active filters, dates included', () => {
    renderPage()
    expect(screen.queryByRole('group', { name: 'Filtros de quedadas' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Hoy' })).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Fechas')).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Filtros' }))
    fireEvent.change(screen.getByLabelText('Fechas'), { target: { value: 'today' } })
    fireEvent.click(screen.getByRole('button', { name: 'Aplicar' }))
    const icon = screen.getByRole('button', { name: 'Filtros (1 activos)' })
    expect(icon).toHaveTextContent('1')
    expect(useEvents).toHaveBeenLastCalledWith(expect.objectContaining({ from: expect.any(String), to: expect.any(String) }), true)
    // Clearing from the sheet removes the indicator
    fireEvent.click(icon)
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Quitar filtros' }))
    expect(screen.getByRole('button', { name: 'Filtros' })).toHaveTextContent('')
  })

  it('creates an event from the + of the header, with no floating button and no search shortcut', () => {
    renderPage()
    expect(screen.getByRole('link', { name: 'Crear quedada' })).toHaveAttribute('href', '/events/new')
    expect(screen.queryByRole('button', { name: 'Crear quedada' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Buscar/ })).not.toBeInTheDocument()
  })

  it('goes back to the list', () => {
    renderPage()
    fireEvent.click(screen.getByRole('button', { name: 'Ver mapa' }))
    fireEvent.click(screen.getByRole('button', { name: 'Ver lista' }))
    expect(screen.queryByTestId('map-section')).not.toBeInTheDocument()
    expect(useEvents).toHaveBeenLastCalledWith(expect.anything(), true)
  })
})
