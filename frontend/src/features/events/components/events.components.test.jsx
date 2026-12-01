import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import AttendButton from './AttendButton.jsx'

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

  it('offers no joining once it has started (T56a), but she can still leave', () => {
    button({}, { inProgress: true })
    expect(screen.getByRole('button', { name: 'Ya ha empezado' })).toBeDisabled()
    expect(screen.queryByRole('button', { name: /Apuntarme|Completo/ })).toBeNull()
  })

  it('also when the list was loaded before the start (T56a)', () => {
    button({}, { startsAt: new Date(Date.now() - 60_000).toISOString(), attendeeCount: 12 })
    expect(screen.getByRole('button', { name: 'Ya ha empezado' })).toBeDisabled()
  })

  it('lets her leave an event in progress she joined (T56a)', () => {
    const { onLeave } = button({}, { inProgress: true, myStatus: 'GOING' })
    fireEvent.click(screen.getByRole('button', { name: /Apuntada/ }))
    expect(onLeave).toHaveBeenCalled()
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

