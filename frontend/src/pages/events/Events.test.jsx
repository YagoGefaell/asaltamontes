import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

vi.mock('../../features/events/components/EventsMapSection.jsx', () => ({
  default: ({ filters }) => <div data-testid="map-section">{filters.mine ? 'mine' : 'all'}</div>,
}))

vi.mock('../../features/events/components/EventsCalendar.jsx', () => ({
  default: () => <div data-testid="calendar-section">calendar</div>,
}))

import Events from './Events.jsx'

function renderPage() {
  return render(<MemoryRouter><Events /></MemoryRouter>)
}

describe('Events page (T56b)', () => {
  it('opens on the calendar with every event, and has no list view, tabs or filter button', () => {
    renderPage()
    expect(screen.getByTestId('calendar-section')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Ver calendario' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.queryByRole('button', { name: 'Ver lista' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Mías' })).toBeNull()
    expect(screen.queryByRole('tab')).toBeNull()
  })

  it('switches to the map, with every event, and back', () => {
    renderPage()
    fireEvent.click(screen.getByRole('button', { name: 'Ver mapa' }))
    expect(screen.getByTestId('map-section')).toHaveTextContent('all')
    expect(screen.queryByTestId('calendar-section')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Ver calendario' }))
    expect(screen.getByTestId('calendar-section')).toBeInTheDocument()
  })

  it('creates an event from the + of the header, with no floating button and no search shortcut', () => {
    renderPage()
    expect(screen.getByRole('link', { name: 'Crear quedada' })).toHaveAttribute('href', '/events/new')
    expect(screen.queryByRole('link', { name: /buscar/i })).toBeNull()
  })
})
