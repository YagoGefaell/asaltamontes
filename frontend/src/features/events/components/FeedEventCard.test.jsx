import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

vi.mock('./EventCard.jsx', () => ({ default: ({ event }) => <article data-testid="event-card">{event.title}</article> }))

import FeedEventCard from './FeedEventCard.jsx'

const inDays = (days) => new Date(Date.now() + days * 86400000).toISOString()
const event = (startsAt) => ({ id: 'e1', title: 'Castrelos', startsAt, timezone: 'UTC' })
const show = (card) => render(<MemoryRouter><FeedEventCard card={card} /></MemoryRouter>)

describe('FeedEventCard (T59c)', () => {
  it('where it was published: just the card', () => {
    show({ event: event(inDays(1)), kind: 'PUBLISHED', at: new Date().toISOString() })
    expect(screen.getByTestId('event-card').textContent).toBe('Castrelos')
    expect(screen.queryByText(/^Es /)).toBeNull()
  })

  it('the day before: «Es mañana» above the card', () => {
    show({ event: event(inDays(1)), kind: 'TOMORROW', at: new Date().toISOString() })
    expect(screen.getByText('Es mañana')).toBeTruthy()
  })

  it('seen the same day it is on: «Es hoy»', () => {
    const later = new Date()
    later.setUTCHours(23, 59, 0, 0)
    show({ event: event(later.toISOString()), kind: 'TOMORROW', at: new Date().toISOString() })
    expect(screen.getByText('Es hoy')).toBeTruthy()
  })
})
