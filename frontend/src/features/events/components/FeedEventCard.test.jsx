import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

vi.mock('./EventCard.jsx', () => ({ default: ({ event }) => <article data-testid="event-card">{event.title}</article> }))

import FeedEventCard from './FeedEventCard.jsx'

const inDays = (days) => new Date(Date.now() + days * 86400000).toISOString()
const event = (startsAt) => ({ id: 'e1', title: 'Castrelos', startsAt, timezone: 'UTC' })
const show = (card) => render(<MemoryRouter><FeedEventCard card={card} /></MemoryRouter>)

describe('FeedEventCard (T59c)', () => {
  it.each(['PUBLISHED', 'TOMORROW'])('%s: just the card, no context line above it (Yago, PR 463)', (kind) => {
    const { container } = show({ event: event(inDays(1)), kind, at: new Date().toISOString() })
    expect(screen.getByTestId('event-card').textContent).toBe('Castrelos')
    expect(container.textContent).toBe('Castrelos')
  })
})
