import { render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/users.service.js', () => ({
  getFirstStepsRequest: vi.fn(), dismissFirstStepsRequest: vi.fn(), setHomeZoneRequest: vi.fn(),
}))
vi.mock('../../events/hooks/useUpcomingNear.js', () => ({ useUpcomingNear: vi.fn() }))
vi.mock('../../communities/services/communities.service.js', () => ({ getRecommendedCommunitiesRequest: vi.fn() }))
vi.mock('../../auth/hooks/useAuth', () => ({ useAuth: () => ({ currentUser: { username: 'ana', homeZone: { city: 'Vigo' } } }) }))

import { getFirstStepsRequest } from '../services/users.service.js'
import { useUpcomingNear } from '../../events/hooks/useUpcomingNear.js'
import { getRecommendedCommunitiesRequest } from '../../communities/services/communities.service.js'
import ProfileFirstSteps from './ProfileFirstSteps.jsx'

const renderIt = () => render(<MemoryRouter><ProfileFirstSteps /></MemoryRouter>)

beforeEach(() => {
  vi.clearAllMocks()
  useUpcomingNear.mockReturnValue({ events: [{ id: 'e-1' }], reload: vi.fn() })
  getRecommendedCommunitiesRequest.mockResolvedValue({
    items: [
      { id: 'c-1', slug: 'corredoras-madrid', name: 'Corredoras de Madrid', city: 'Madrid', verified: true },
      { id: 'c-2', slug: 'asaltamontes-vigo', name: 'Asaltamontes Vigo', city: 'Vigo', verified: true },
    ],
    nextBefore: null,
  })
})

describe('ProfileFirstSteps (T86a)', () => {
  it('leads to the verified community of her zone and to the next event near her', async () => {
    getFirstStepsRequest.mockResolvedValue({ visible: true, zone: true, community: false, event: false })
    renderIt()
    expect(await screen.findByRole('link', { name: /Únete a Asaltamontes Vigo/ })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Apúntate a una quedada/ })).toHaveAttribute('href', '/events/e-1')
  })

  it('not new: no card, and nothing else is asked for', async () => {
    getFirstStepsRequest.mockResolvedValue({ visible: false, zone: true, community: true, event: true })
    const { container } = renderIt()
    await waitFor(() => expect(getFirstStepsRequest).toHaveBeenCalled())
    expect(container).toBeEmptyDOMElement()
    expect(getRecommendedCommunitiesRequest).not.toHaveBeenCalled()
    expect(useUpcomingNear).not.toHaveBeenCalled()
  })
})
