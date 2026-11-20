import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../features/events/components/EventsMapSection.jsx', () => ({
  default: ({ filters }) => <div data-testid="map-section">{filters.mine ? 'mine' : 'all'}</div>,
}))

vi.mock('../../features/events/components/EventsCalendar.jsx', () => ({
  default: ({ mine }) => <div data-testid="calendar-section">{mine ? 'mine' : 'all'}</div>,
}))

import Events from './Events.jsx'

function renderPage() {
  return render(<MemoryRouter><Events /></MemoryRouter>)
}

describe('Events page (T56b)', () => {
  beforeEach(() => {
    sessionStorage.clear()
  })

  it('opens on the calendar, with all the events, and has no list view any more', () => {
    renderPage()
    expect(screen.getByTestId('calendar-section')).toHaveTextContent('all')
    expect(screen.getByRole('button', { name: 'Ver calendario' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.queryByRole('button', { name: 'Ver lista' })).toBeNull()
    expect(screen.queryByRole('tab')).toBeNull()
  })

  it('switches to the map and back, keeping the filter', () => {
    renderPage()
    fireEvent.click(screen.getByRole('button', { name: 'Mías' }))
    fireEvent.click(screen.getByRole('button', { name: 'Ver mapa' }))
    expect(screen.getByTestId('map-section')).toHaveTextContent('mine')
    expect(screen.queryByTestId('calendar-section')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Ver calendario' }))
    expect(screen.getByTestId('calendar-section')).toHaveTextContent('mine')
  })

  it('«Mías» is one chip that turns on and off (D-047), remembered in the session', () => {
    const { unmount } = renderPage()
    const chip = screen.getByRole('button', { name: 'Mías' })
    expect(chip).toHaveAttribute('aria-pressed', 'false')
    fireEvent.click(chip)
    expect(chip).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByTestId('calendar-section')).toHaveTextContent('mine')
    unmount()

    renderPage()
    expect(screen.getByRole('button', { name: 'Mías' })).toHaveAttribute('aria-pressed', 'true')
    fireEvent.click(screen.getByRole('button', { name: 'Mías' }))
    expect(screen.getByTestId('calendar-section')).toHaveTextContent('all')
  })

  it('creates an event from the + of the header, with no floating button and no search shortcut', () => {
    renderPage()
    expect(screen.getByRole('link', { name: 'Crear quedada' })).toHaveAttribute('href', '/events/new')
    expect(screen.queryByRole('link', { name: /buscar/i })).toBeNull()
  })
})
