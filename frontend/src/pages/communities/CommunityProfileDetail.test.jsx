import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import CommunityProfileDetail from './CommunityProfileDetail.jsx'
import { useCommunityDetail } from '../../features/communities/hooks/useCommunityDetail'
import { useSearchSection } from '../../features/search/hooks/useSearchSection'

vi.mock('../../features/communities/hooks/useCommunityDetail', () => ({ useCommunityDetail: vi.fn() }))
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ currentUser: { username: 'ana' } }) }))
vi.mock('../../features/search/hooks/useSearchSection', () => ({ useSearchSection: vi.fn() }))
vi.mock('../../features/events/components/EventCard', () => ({ default: ({ event }) => <p>Tarjeta {event.title}</p> }))
vi.mock('../../features/events/services/events.service', () => ({ getCommunityEventsRequest: vi.fn() }))
vi.mock('../../features/communities/services/communities.service', () => ({
  joinCommunityRequest: vi.fn(), leaveCommunityRequest: vi.fn(),
}))
vi.mock('../../features/reports/components/ReportMenu', () => ({ default: () => null }))
vi.mock('./CommunityFeed', () => ({ default: () => <p>Lista de la comunidad</p> }))

const open = (role, extra = {}, events = []) => {
  useSearchSection.mockReturnValue({ items: events, loading: false, error: null, hasMore: false })
  useCommunityDetail.mockReturnValue({
    community: { id: 'c1', slug: 'cabras', name: 'Cabras', role, memberCount: 3, ...extra },
    setCommunity: vi.fn(), loading: false, error: null,
  })
  render(
    <MemoryRouter initialEntries={['/communities/cabras']}>
      <Routes>
        <Route path="/communities/:slug" element={<CommunityProfileDetail />} />
        <Route path="/communities/:slug/members" element={<p>Pantalla de miembros</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('CommunityProfileDetail actions', () => {
  it('the owner sees a label next to the name, with no disabled-looking button nor a chat button (T65c)', () => {
    open('OWNER')
    expect(screen.getByText('Eres capitana')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /propietaria/i })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Chat' })).toBeNull()
    expect(screen.getByRole('button', { name: 'Ir a ajustes de comunidad' })).toBeInTheDocument()
  })

  it('a plain member has no settings button', () => {
    open('MEMBER')
    expect(screen.queryByRole('button', { name: 'Ir a ajustes de comunidad' })).toBeNull()
  })

  it('a plain member still in the archived chat gets the settings button, to read it (T65c)', () => {
    open('MEMBER', { archivedChat: true })
    expect(screen.getByRole('button', { name: 'Ir a ajustes de comunidad' })).toBeInTheDocument()
  })

  it('the old slug of a merged community lands on the one it went into (T66)', () => {
    // The API answers the old slug with a 301 that fetch follows: the detail is the kept community's
    useSearchSection.mockReturnValue({ items: [], loading: false, error: null, hasMore: false })
    useCommunityDetail.mockReturnValue({
      community: { id: 'c2', slug: 'asaltamontes-vigo', name: 'Asaltamontes Vigo', role: 'MEMBER', memberCount: 9 },
      setCommunity: vi.fn(), loading: false, error: null,
    })
    render(
      <MemoryRouter initialEntries={['/communities/vigo-viejo']}>
        <Routes>
          <Route path="/communities/:slug" element={<CommunityProfileDetail />} />
        </Routes>
      </MemoryRouter>,
    )
    expect(useCommunityDetail).toHaveBeenLastCalledWith('asaltamontes-vigo')
  })

  it('a member keeps the leave button and no label', () => {
    open('MEMBER')
    expect(screen.queryByText('Eres capitana')).toBeNull()
    expect(screen.getByRole('button', { name: 'Salir de la comunidad' })).toBeInTheDocument()
  })
})

describe('CommunityProfileDetail highlights (T65a)', () => {
  it('shows the next event first, then the city, the captains, the seal and the last 30 days', () => {
    open('MEMBER', {
      city: 'Vigo', province: 'Pontevedra', verified: true, eventsLast30Days: 4,
      captains: [
        { username: 'irene', fullName: 'Irene Pazos', role: 'OWNER' },
        { username: 'bea', fullName: null, role: 'MODERATOR' },
      ],
    }, [{ id: 'e1', title: 'Monte Alba' }, { id: 'e2', title: 'Galiñeiro' }])

    const next = screen.getByRole('region', { name: 'Próxima quedada' })
    expect(next).toHaveTextContent('Tarjeta Monte Alba')
    expect(next).not.toHaveTextContent('Galiñeiro')
    const facts = screen.getByRole('list', { name: 'Sobre la comunidad' })
    const items = Array.from(facts.querySelectorAll('li')).map((li) => li.textContent)
    expect(items).toEqual([
      'Vigo, Pontevedra', expect.stringMatching(/^Capitanas.*Irene.*bea$/), 'Verificada por Asaltamontes',
      '4 quedadas en los últimos 30 días',
    ])
    expect(screen.getByRole('link', { name: /Irene/ })).toHaveAttribute('href', '/users/irene')
  })

  it('without an upcoming event a member is asked to organize the next one', () => {
    open('MEMBER')
    expect(screen.getByText('No hay ninguna a la vista.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '¿Organizas la próxima?' })).toHaveAttribute('href', '/events/new?community=c1')
  })

  it('without an upcoming event someone outside gets no action, and nothing is said about an empty month', () => {
    open(null, { eventsLast30Days: 0, captains: [] })
    expect(screen.getByText('No hay ninguna a la vista.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: '¿Organizas la próxima?' })).toBeNull()
    expect(screen.queryByRole('list', { name: 'Sobre la comunidad' })).toBeNull()
  })

  it('one event in the last 30 days is said in singular', () => {
    open('MEMBER', { eventsLast30Days: 1 })
    expect(screen.getByText('1 quedada en los últimos 30 días')).toBeInTheDocument()
  })
})

describe('CommunityProfileDetail list (T65b)', () => {
  it('has no tabs: the list follows the header, and «Miembros» opens their screen', () => {
    open('MEMBER')
    expect(screen.queryByRole('tablist')).toBeNull()
    expect(screen.getByText('Lista de la comunidad')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Ver miembros' }))
    expect(screen.getByText('Pantalla de miembros')).toBeInTheDocument()
  })
})
