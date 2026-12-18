import { act, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import CommunityProfileDetail from './CommunityProfileDetail.jsx'
import { getCommunityRequest } from '../../features/communities/services/communities.service'

vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ currentUser: { username: 'ana' } }) }))
vi.mock('../../features/search/hooks/useSearchSection', () => ({
  useSearchSection: () => ({ items: [], loading: false, error: null, hasMore: false }),
}))
vi.mock('../../features/events/services/events.service', () => ({ getCommunityEventsRequest: vi.fn() }))
vi.mock('../../features/communities/services/communities.service', () => ({
  getCommunityRequest: vi.fn(), joinCommunityRequest: vi.fn(), leaveCommunityRequest: vi.fn(),
}))
vi.mock('../../features/reports/components/ReportMenu', () => ({ default: () => null }))
vi.mock('./CommunityFeed', () => ({ default: () => null }))
vi.mock('./CommunityPastEvents', () => ({ default: () => null }))
vi.mock('../../features/communities/hooks/useCommunityPastEvents', () => ({
  useCommunityPastEvents: () => ({ canSee: false, items: [], loading: false, error: null, hasMore: false }),
}))

const vigo = { id: 'c1', slug: 'trail-vigo', name: 'Trail Vigo', role: 'OWNER', memberCount: 3 }
const madrid = { id: 'c2', slug: 'corredoras-de-madrid', name: 'Corredoras de Madrid', role: null, memberCount: 5 }

// One pending answer per slug, resolved by each test when it wants
let pending
const answer = async (slug, community) => {
  await act(async () => {
    pending[slug](community)
  })
}

// Moves to Madrid inside the same router, as back/forward does: the page is not unmounted
function Harness() {
  const navigate = useNavigate()
  const { pathname } = useLocation()
  return (
    <>
      <p data-testid="path">{pathname}</p>
      <button type="button" onClick={() => navigate('/communities/corredoras-de-madrid')}>Ir a Madrid</button>
    </>
  )
}
const goToMadrid = () => fireEvent.click(screen.getByRole('button', { name: 'Ir a Madrid' }))

const openAt = (path) =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <Harness />
      <Routes>
        <Route path="/communities/:slug" element={<CommunityProfileDetail />} />
      </Routes>
    </MemoryRouter>,
  )

describe('CommunityProfileDetail when the slug changes without unmounting (BUG-203)', () => {
  beforeEach(() => {
    pending = {}
    getCommunityRequest.mockReset()
    getCommunityRequest.mockImplementation((slug) => new Promise((resolve) => { pending[slug] = resolve }))
  })

  it('shows the new community and stays on its URL, not on the previous one', async () => {
    openAt('/communities/trail-vigo')
    await answer('trail-vigo', vigo)
    expect(screen.getByRole('heading', { name: /Trail Vigo/ })).toBeInTheDocument()

    goToMadrid()
    // While the new one loads, the previous one is neither shown nor redirected to
    expect(screen.queryByText('Trail Vigo')).toBeNull()
    expect(screen.getByTestId('path')).toHaveTextContent('/communities/corredoras-de-madrid')

    await answer('corredoras-de-madrid', madrid)
    expect(screen.getByRole('heading', { name: /Corredoras de Madrid/ })).toBeInTheDocument()
    expect(screen.queryByText('Eres capitana')).toBeNull()
    expect(screen.getByTestId('path')).toHaveTextContent('/communities/corredoras-de-madrid')
  })

  it('drops a late answer for a slug she already left', async () => {
    openAt('/communities/trail-vigo')
    goToMadrid()
    await answer('corredoras-de-madrid', madrid)
    await answer('trail-vigo', vigo)

    expect(screen.getByRole('heading', { name: /Corredoras de Madrid/ })).toBeInTheDocument()
    expect(screen.queryByText('Trail Vigo')).toBeNull()
    expect(screen.getByTestId('path')).toHaveTextContent('/communities/corredoras-de-madrid')
  })

  it('still moves a link by name to the canonical slug', async () => {
    openAt('/communities/Trail Vigo')
    await answer('Trail Vigo', vigo)

    expect(screen.getByTestId('path')).toHaveTextContent('/communities/trail-vigo')
  })
})
