import { act, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import EventActionBar from './EventActionBar.jsx'
import { cheerFor } from '../utils/eventFormat.js'

const future = new Date(Date.now() + 3 * 24 * 3600 * 1000).toISOString()
const base = { id: 'e1', status: 'SCHEDULED', startsAt: future, timezone: 'Europe/Madrid', attendeeCount: 3, capacity: 10, myStatus: null }
const handlers = () => ({ onJoin: vi.fn(), onMaybe: vi.fn(), onLeave: vi.fn() })

beforeEach(() => vi.useFakeTimers({ shouldAdvanceTime: true }))
afterEach(() => vi.useRealTimers())

describe('EventActionBar (T62b)', () => {
  it('offers «Voy» as the main action and «Puede que sí» next to it', () => {
    const h = handlers()
    render(<EventActionBar event={base} {...h} />)
    fireEvent.click(screen.getByRole('button', { name: 'Puede que sí' }))
    expect(h.onMaybe).toHaveBeenCalled()
    fireEvent.click(screen.getByRole('button', { name: 'Voy' }))
    expect(h.onJoin).toHaveBeenCalled()
  })

  it('full, the main action is the waitlist', () => {
    render(<EventActionBar event={{ ...base, attendeeCount: 10 }} {...handlers()} />)
    expect(screen.getByRole('button', { name: 'Lista de espera' })).toBeInTheDocument()
  })

  it('«Voy» turns into the confirmation in the bar, then «Ya vas · Cancelar» (UX-12, no pop-up)', () => {
    const h = handlers()
    const { rerender } = render(<EventActionBar event={base} {...h} />)
    fireEvent.click(screen.getByRole('button', { name: 'Voy' }))
    rerender(<EventActionBar event={{ ...base, myStatus: 'GOING' }} {...h} />)
    expect(screen.getByRole('status')).toHaveTextContent(cheerFor(future, 'Europe/Madrid'))
    expect(screen.queryByRole('dialog')).toBeNull()
    act(() => vi.advanceTimersByTime(3000))
    expect(screen.getByText('Ya vas')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar mi plaza' }))
    expect(h.onLeave).toHaveBeenCalled()
  })

  it('no confirmation when she landed on the waitlist, nor when promoted later', () => {
    const h = handlers()
    const { rerender } = render(<EventActionBar event={{ ...base, attendeeCount: 10 }} {...h} />)
    fireEvent.click(screen.getByRole('button', { name: 'Lista de espera' }))
    rerender(<EventActionBar event={{ ...base, attendeeCount: 10, myStatus: 'WAITLIST', myWaitlistPosition: 2 }} {...h} />)
    expect(screen.queryByRole('status')).toBeNull()
    expect(screen.getByText('En espera · 2.ª')).toBeInTheDocument()
    // Promoted later from the waitlist: no cheer, she did not just tap
    act(() => vi.advanceTimersByTime(3000))
    rerender(<EventActionBar event={{ ...base, myStatus: 'GOING' }} {...h} />)
    expect(screen.getByText('Ya vas')).toBeInTheDocument()
  })

  it('«Puede que sí» stays pressed and a tap takes it back; «Voy» is still there', () => {
    const h = handlers()
    render(<EventActionBar event={{ ...base, myStatus: 'MAYBE' }} {...h} />)
    const maybe = screen.getByRole('button', { name: 'Puede que sí' })
    expect(maybe).toHaveAttribute('aria-pressed', 'true')
    fireEvent.click(maybe)
    expect(h.onLeave).toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Voy' })).toBeInTheDocument()
  })

  it('is not there for the organizer, a draft, a cancelled event or once it started for someone who is not in', () => {
    const { container, rerender } = render(<EventActionBar event={base} isOrganizer {...handlers()} />)
    expect(container).toBeEmptyDOMElement()
    for (const status of ['DRAFT', 'CANCELLED', 'FINISHED']) {
      rerender(<EventActionBar event={{ ...base, status }} {...handlers()} />)
      expect(container).toBeEmptyDOMElement()
    }
    rerender(<EventActionBar event={{ ...base, startsAt: new Date(Date.now() - 60000).toISOString() }} {...handlers()} />)
    expect(container).toBeEmptyDOMElement()
  })
})

describe('cheerFor', () => {
  const now = Date.parse('2026-12-01T10:00:00Z')
  it('says when in words', () => {
    expect(cheerFor('2026-12-01T18:00:00Z', 'Europe/Madrid', 'es-ES', now)).toBe('¡Te esperamos hoy!')
    expect(cheerFor('2026-12-02T18:00:00Z', 'Europe/Madrid', 'es-ES', now)).toBe('¡Te esperamos mañana!')
    expect(cheerFor('2026-12-06T09:00:00Z', 'Europe/Madrid', 'es-ES', now)).toBe('¡Te esperamos el domingo!')
    expect(cheerFor('2027-03-07T09:00:00Z', 'Europe/Madrid', 'es-ES', now)).toBe('¡Te esperamos el 7 de marzo!')
  })

  it('has nothing to leave once the event was celebrated (BUG-154)', () => {
    const past = new Date(Date.now() - 4 * 3600 * 1000).toISOString()
    const { container } = render(
      <EventActionBar event={{ ...base, startsAt: past, myStatus: 'GOING', celebratedAt: new Date().toISOString() }} {...handlers()} />,
    )
    expect(container).toBeEmptyDOMElement()
  })

  it('the check of «Ya vas» goes after the text', () => {
    render(<EventActionBar event={{ ...base, myStatus: 'GOING' }} {...handlers()} />)
    const state = screen.getByText('Ya vas')
    expect(state.lastElementChild?.tagName.toLowerCase()).toBe('svg')
    expect(state.firstChild.nodeType).toBe(Node.TEXT_NODE)
  })

  it('from the reminder of a series (T80c), «Cancelar» stands out and still leaves only this one', () => {
    const h = handlers()
    const { rerender } = render(<EventActionBar event={{ ...base, myStatus: 'GOING' }} {...h} />)
    expect(screen.getByRole('button', { name: 'Cancelar mi plaza' })).not.toHaveClass('event-bar__leave--asked')
    rerender(<EventActionBar event={{ ...base, myStatus: 'GOING' }} highlightLeave {...h} />)
    const cancel = screen.getByRole('button', { name: 'Cancelar mi plaza' })
    expect(cancel).toHaveClass('event-bar__leave--asked')
    fireEvent.click(cancel)
    expect(h.onLeave).toHaveBeenCalled()
  })
})
