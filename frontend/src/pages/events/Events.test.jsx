import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../features/events/components/EventsMapSection.jsx', () => ({
  default: ({ filters }) => <div data-testid="map-section">{filters.mine ? 'mine' : 'all'}</div>,
}))

vi.mock('../../features/events/components/EventsCalendar.jsx', () => ({
  default: () => <div data-testid="calendar-section">calendar</div>,
}))

vi.mock('../../features/events/components/EventsList.jsx', () => ({
  default: () => <div data-testid="list-section">list</div>,
}))

import Events from './Events.jsx'

function renderPage() {
  return render(<MemoryRouter><Events /></MemoryRouter>)
}

describe('Events page (T56b, T110)', () => {
  beforeEach(() => sessionStorage.clear())

  it('opens on the list, with no tabs or filter button (T110)', () => {
    renderPage()
    expect(screen.getByTestId('list-section')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Ver lista' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.queryByTestId('calendar-section')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Mías' })).toBeNull()
    expect(screen.queryByRole('tab')).toBeNull()
  })

  it('switches to the calendar and the map, with every event, and back to the list', () => {
    renderPage()
    fireEvent.click(screen.getByRole('button', { name: 'Ver calendario' }))
    expect(screen.getByTestId('calendar-section')).toBeInTheDocument()
    expect(screen.queryByTestId('list-section')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Ver mapa' }))
    expect(screen.getByTestId('map-section')).toHaveTextContent('all')
    expect(screen.queryByTestId('calendar-section')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Ver lista' }))
    expect(screen.getByTestId('list-section')).toBeInTheDocument()
  })

  it('remembers the view for the session (T110)', () => {
    const { unmount } = renderPage()
    fireEvent.click(screen.getByRole('button', { name: 'Ver calendario' }))
    unmount()
    renderPage()
    expect(screen.getByTestId('calendar-section')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Ver calendario' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('ignores an unknown saved view and opens on the list', () => {
    sessionStorage.setItem('events.view', 'grid')
    renderPage()
    expect(screen.getByTestId('list-section')).toBeInTheDocument()
  })

  it('has the search in the header and no + of its own: creating is the + of the bar (T63)', () => {
    renderPage()
    expect(screen.getByRole('link', { name: 'Buscar' })).toHaveAttribute('href', '/search')
    expect(screen.queryByRole('link', { name: 'Crear quedada' })).toBeNull()
  })
})
