import { render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/events.service.js', () => ({ getSimilarEventsRequest: vi.fn() }))
vi.mock('./EventCard.jsx', () => ({ default: ({ event, variant }) => <article data-testid="card" data-variant={variant}>{event.title}</article> }))

import { getSimilarEventsRequest } from '../services/events.service.js'
import SimilarEventNotice from './SimilarEventNotice.jsx'

const AT = '2999-01-02T08:30:00.000Z'
const SLOW = { timeout: 3000 }

function renderNotice(props) {
  return render(<MemoryRouter><SimilarEventNotice {...props} /></MemoryRouter>)
}

beforeEach(() => vi.clearAllMocks())

describe('SimilarEventNotice (T78)', () => {
  it('with a time and a point, says there is one near and shows the closest as a compact card', async () => {
    getSimilarEventsRequest.mockResolvedValue([{ id: 'e1', title: 'Rodaje del faro' }, { id: 'e2', title: 'Otra' }])
    renderNotice({ startsAt: AT, latitude: 42.2, longitude: -8.7 })

    expect(await screen.findByText('Ya hay una quedada cerca a esa hora', {}, SLOW)).toBeInTheDocument()
    const cards = screen.getAllByTestId('card')
    expect(cards.map((c) => c.textContent)).toEqual(['Rodaje del faro'])
    expect(cards[0].dataset.variant).toBe('compact')
    expect(getSimilarEventsRequest).toHaveBeenCalledWith({ startsAt: AT, latitude: 42.2, longitude: -8.7 })
  })

  it('without a time or a point it asks nothing and shows nothing', async () => {
    renderNotice({ startsAt: null, latitude: 42.2, longitude: -8.7 })
    renderNotice({ startsAt: AT, latitude: null, longitude: null })
    await new Promise((resolve) => setTimeout(resolve, 700))
    expect(getSimilarEventsRequest).not.toHaveBeenCalled()
    expect(screen.queryByTestId('similar-event')).toBeNull()
  })

  it('nothing near, or the request failing, shows nothing', async () => {
    getSimilarEventsRequest.mockResolvedValueOnce([])
    const { unmount } = renderNotice({ startsAt: AT, latitude: 42.2, longitude: -8.7 })
    await waitFor(() => expect(getSimilarEventsRequest).toHaveBeenCalledTimes(1), SLOW)
    expect(screen.queryByTestId('similar-event')).toBeNull()
    unmount()

    getSimilarEventsRequest.mockRejectedValueOnce(new Error('boom'))
    renderNotice({ startsAt: AT, latitude: 42.2, longitude: -8.7 })
    await waitFor(() => expect(getSimilarEventsRequest).toHaveBeenCalledTimes(2), SLOW)
    expect(screen.queryByTestId('similar-event')).toBeNull()
    expect(screen.queryByText('boom')).toBeNull()
  })
})
