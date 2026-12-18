import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import CommunityPastEvents from './CommunityPastEvents.jsx'
import { useCommunityPastEvents } from '../../features/communities/hooks/useCommunityPastEvents'
import { getCommunityPastEventsRequest } from '../../features/events/services/events.service'

vi.mock('../../features/events/services/events.service', () => ({ getCommunityPastEventsRequest: vi.fn() }))
vi.mock('../../features/events/components/EventCard', () => ({
  default: ({ event, variant }) => <div data-testid="card">{variant} {event.title}</div>,
}))

const community = { id: 'c1', slug: 'cabras', name: 'Cabras', role: 'MEMBER', visibility: 'PUBLIC' }
function Strip({ community: target }) {
  return <CommunityPastEvents section={useCommunityPastEvents(target)} />
}
const renderStrip = (over = {}) => render(<MemoryRouter><Strip community={{ ...community, ...over }} /></MemoryRouter>)

beforeEach(() => {
  vi.clearAllMocks()
})

describe('CommunityPastEvents (Yago, PR 456)', () => {
  it('a sideways strip of compact cards, the most recent first, that brings the next page at its end', async () => {
    getCommunityPastEventsRequest
      .mockResolvedValueOnce({ items: [{ id: 'e2', title: 'Galiñeiro' }, { id: 'e1', title: 'Monte Alba' }], hasMore: true })
      .mockResolvedValueOnce({ items: [{ id: 'e0', title: 'Castrove' }], hasMore: false })
    renderStrip()

    const strip = await screen.findByRole('region', { name: 'Últimas quedadas' })
    expect(strip.querySelector('ul.upcoming-strip')).not.toBeNull()
    expect(strip.querySelector('.cp-past__strip--single')).toBeNull()
    expect(screen.getAllByTestId('card').map((el) => el.textContent)).toEqual(['compact Galiñeiro', 'compact Monte Alba'])
    expect(getCommunityPastEventsRequest).toHaveBeenCalledWith('cabras', { page: 0 })

    fireEvent.click(screen.getByRole('button', { name: 'Ver más' }))
    expect(await screen.findByText('compact Castrove')).toBeInTheDocument()
    expect(getCommunityPastEventsRequest).toHaveBeenLastCalledWith('cabras', { page: 1 })
    expect(screen.queryByRole('button', { name: 'Ver más' })).toBeNull()
  })

  it('a lone event takes the whole width instead of staying to one side', async () => {
    getCommunityPastEventsRequest.mockResolvedValue({ items: [{ id: 'e1', title: 'Monte Alba' }], hasMore: false })
    renderStrip()
    const strip = await screen.findByRole('region', { name: 'Últimas quedadas' })
    expect(strip.querySelector('ul.upcoming-strip.cp-past__strip--single')).not.toBeNull()
  })

  it('says nothing when the community has not held any yet', async () => {
    getCommunityPastEventsRequest.mockResolvedValue({ items: [], hasMore: false })
    const { container } = renderStrip()
    await vi.waitFor(() => expect(getCommunityPastEventsRequest).toHaveBeenCalled())
    expect(container).toBeEmptyDOMElement()
  })

  it('someone outside a private community does not get it, as with the wall', () => {
    const { container } = renderStrip({ visibility: 'PRIVATE', role: null })
    expect(getCommunityPastEventsRequest).not.toHaveBeenCalled()
    expect(container).toBeEmptyDOMElement()
  })

  it('a failed strip shows the error and retries', async () => {
    getCommunityPastEventsRequest.mockRejectedValueOnce(new Error('Sin conexión'))
      .mockResolvedValueOnce({ items: [{ id: 'e1', title: 'Monte Alba' }], hasMore: false })
    renderStrip()
    fireEvent.click(await screen.findByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('compact Monte Alba')).toBeInTheDocument()
  })
})
