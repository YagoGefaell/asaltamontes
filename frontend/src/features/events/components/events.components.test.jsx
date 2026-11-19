import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import AttendButton from './AttendButton.jsx'
import EventCard from './EventCard.jsx'
import EventFilters from './EventFilters.jsx'
import { EMPTY_FILTERS } from '../utils/eventFilters.js'

const event = { id: 1, status: 'SCHEDULED', capacity: 12, attendeeCount: 7, myStatus: null }

function button(props = {}, ev = {}) {
  const onJoin = vi.fn()
  const onLeave = vi.fn()
  render(<AttendButton event={{ ...event, ...ev }} onJoin={onJoin} onLeave={onLeave} {...props} />)
  return { onJoin, onLeave }
}

describe('AttendButton states', () => {
  it('lets her join', () => {
    const { onJoin } = button()
    fireEvent.click(screen.getByRole('button', { name: 'Apuntarme' }))
    expect(onJoin).toHaveBeenCalled()
  })

  it('shows she is inside and leaves on tap', () => {
    const { onLeave } = button({}, { myStatus: 'GOING' })
    fireEvent.click(screen.getByRole('button', { name: /Apuntada/ }))
    expect(onLeave).toHaveBeenCalled()
  })

  it('shows the waitlist state on the button (the position goes in its own line of the detail)', () => {
    button({}, { myStatus: 'WAITLIST' })
    expect(screen.getByRole('button', { name: /En lista de espera/ })).toBeInTheDocument()
  })

  it('offers the waitlist when the event is full', () => {
    const { onJoin } = button({}, { attendeeCount: 12 })
    fireEvent.click(screen.getByRole('button', { name: /Completo/ }))
    expect(onJoin).toHaveBeenCalled()
  })

  it('is disabled when cancelled or finished', () => {
    button({}, { status: 'CANCELLED' })
    expect(screen.getByRole('button', { name: 'Cancelado' })).toBeDisabled()
    button({}, { status: 'FINISHED' })
    expect(screen.getByRole('button', { name: 'Finalizada' })).toBeDisabled()
  })

  it('renders no button for the organizer (the detail shows a label instead)', () => {
    button({ isOrganizer: true })
    expect(screen.queryByRole('button')).toBeNull()
  })

  it('is disabled while a request is pending', () => {
    button({ pending: true })
    expect(screen.getByRole('button', { name: 'Apuntarme' })).toBeDisabled()
  })
})

describe('EventCard', () => {
  it('shows date, title, places and links to the detail', () => {
    render(
      <MemoryRouter>
        <EventCard
          event={{
            id: 9, title: 'Subida al Mulhacén', type: 'TRAINING', level: 'ADVANCED', startsAt: '2026-10-24T07:30:00Z',
            timezone: 'Europe/Madrid', meetingPointName: 'Aparcamiento', city: 'Granada', distanceKm: 12.5,
            elevationGainM: 900, capacity: 12, attendeeCount: 12,
          }}
        />
      </MemoryRouter>,
    )
    expect(screen.getByRole('link')).toHaveAttribute('href', '/events/9')
    expect(screen.getByText('Subida al Mulhacén')).toBeInTheDocument()
    expect(screen.getByText(/12\/12 · completo/)).toBeInTheDocument()
    expect(screen.getByText(/12[.,]5 km/)).toBeInTheDocument()
    expect(screen.queryByText(/Avanzado/)).not.toBeInTheDocument() // D-045: a cached API may still send level
  })

  it('turns the date block turquoise and says «Ahora» only while it is in progress', () => {
    const base = { id: 9, title: 'Ruta', type: 'TRIP', startsAt: '2026-10-24T07:30:00Z', timezone: 'Europe/Madrid', capacity: 12, attendeeCount: 5 }
    const { container, rerender } = render(<MemoryRouter><EventCard event={{ ...base, inProgress: true }} /></MemoryRouter>)
    expect(container.querySelector('.event-card__date--live')).toHaveTextContent('Ahora')
    expect(screen.getByText(/En curso/)).toBeInTheDocument() // for screen readers
    rerender(<MemoryRouter><EventCard event={{ ...base, inProgress: false }} /></MemoryRouter>)
    expect(container.querySelector('.event-card__date--live')).toBeNull()
    expect(screen.queryByText(/En curso/)).not.toBeInTheDocument()
  })

  it('in a day section the block gives the time instead of the day', () => {
    const base = { id: 9, title: 'Ruta', type: 'TRIP', startsAt: '2026-10-24T07:30:00Z', timezone: 'Europe/Madrid', capacity: 12, attendeeCount: 5 }
    const { container } = render(<MemoryRouter><EventCard event={base} grouped /></MemoryRouter>)
    expect(container.querySelector('.event-card__time')).toHaveTextContent('09:30')
    expect(container.querySelector('.event-card__day')).toBeNull()
  })

  it('stacks the avatars of attendeePreview (thumb)', () => {
    const { container } = render(
      <MemoryRouter>
        <EventCard
          event={{
            id: 9, title: 'Ruta', type: 'TRAINING', startsAt: '2026-10-24T07:30:00Z', timezone: 'Europe/Madrid',
            capacity: 12, attendeeCount: 5,
            attendeePreview: [
              { username: 'ana', fullName: 'Ana', avatar: { thumb: '/media/avatar/a/thumb.jpg' } },
              { username: 'bea', fullName: 'Bea', avatar: null },
            ],
          }}
        />
      </MemoryRouter>,
    )
    const avatars = container.querySelector('.event-card__avatars')
    expect(avatars.children).toHaveLength(2)
    expect(avatars.querySelector('img')).toHaveAttribute('src', '/media/avatar/a/thumb.jpg')
  })
})

describe('EventFilters', () => {
  const sheet = (filters) => {
    const onChange = vi.fn()
    const onClose = vi.fn()
    render(<EventFilters open filters={filters} onChange={onChange} onClose={onClose} />)
    return { onChange, onClose }
  }

  it('has dates, type, city and "mis quedadas" in the sheet and no chips', () => {
    sheet(EMPTY_FILTERS)
    expect(screen.getByLabelText('Fechas')).toBeInTheDocument()
    expect(screen.getByLabelText('Tipo')).toBeInTheDocument()
    expect(screen.queryByLabelText('Nivel')).not.toBeInTheDocument() // D-045
    expect(screen.getByLabelText('Ciudad')).toBeInTheDocument()
    expect(screen.getByLabelText('Solo mis quedadas')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Hoy' })).not.toBeInTheDocument()
  })

  it('applies the draft (dates, city, mine) only on "Aplicar"', () => {
    const { onChange, onClose } = sheet({ ...EMPTY_FILTERS })
    fireEvent.change(screen.getByLabelText('Fechas'), { target: { value: 'weekend' } })
    fireEvent.change(screen.getByLabelText('Ciudad'), { target: { value: ' Granada ' } })
    fireEvent.click(screen.getByLabelText('Solo mis quedadas'))
    expect(onChange).not.toHaveBeenCalled()
    fireEvent.click(screen.getByRole('button', { name: 'Aplicar' }))
    expect(onChange).toHaveBeenCalledWith({ ...EMPTY_FILTERS, date: 'weekend', city: 'Granada', mine: true })
    expect(onClose).toHaveBeenCalled()
  })

  it('clears every filter, dates included', () => {
    const { onChange } = sheet({ ...EMPTY_FILTERS, date: 'today', type: 'RACE' })
    fireEvent.click(screen.getByRole('button', { name: 'Quitar filtros' }))
    expect(onChange).toHaveBeenCalledWith(EMPTY_FILTERS)
  })
})
