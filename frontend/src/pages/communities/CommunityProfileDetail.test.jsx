import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import CommunityProfileDetail from './CommunityProfileDetail.jsx'
import { useCommunityDetail } from '../../features/communities/hooks/useCommunityDetail'
import { useSearchSection } from '../../features/search/hooks/useSearchSection'
import i18n from '../../i18n/index.js'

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
const past = vi.hoisted(() => ({ items: [] }))
vi.mock('./CommunityPastEvents', () => ({ default: () => <p>Últimas quedadas</p> }))
vi.mock('../../features/communities/hooks/useCommunityPastEvents', () => ({
  useCommunityPastEvents: () => ({ canSee: true, items: past.items, loading: false, error: null, hasMore: false }),
}))

const open = (role, extra = {}, events = [], pastEvents = []) => {
  past.items = pastEvents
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
        <Route path="/events/new" element={<NewEventProbe />} />
      </Routes>
    </MemoryRouter>,
  )
}

function NewEventProbe() {
  const { search } = useLocation()
  return <p>Nueva quedada {search}</p>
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

describe('CommunityProfileDetail «Crear quedada» (T114, C-4)', () => {
  it.each(['OWNER', 'MODERATOR'])('a captain (%s) opens the new event with the community chosen', (role) => {
    open(role)
    fireEvent.click(screen.getByRole('button', { name: 'Crear quedada' }))
    expect(screen.getByText('Nueva quedada ?community=c1')).toBeInTheDocument()
  })

  it.each(['MEMBER', null])('anyone else (%s) does not get it', (role) => {
    open(role)
    expect(screen.queryByRole('button', { name: 'Crear quedada' })).toBeNull()
  })
})

describe('CommunityProfileDetail highlights (T65a)', () => {
  it('shows the city under the description, no seal line, then the next event and the last ones (Yago, PR 456)', () => {
    open('MEMBER', { city: 'Vigo', province: 'Pontevedra', verified: true, description: 'Corremos los domingos' },
      [{ id: 'e1', title: 'Monte Alba' }, { id: 'e2', title: 'Galiñeiro' }])

    const location = screen.getByText('Vigo, Pontevedra').closest('p')
    expect(location).toHaveClass('cp-location')
    expect(location.previousElementSibling).toHaveTextContent('Corremos los domingos')
    expect(screen.queryByText(/Verificada por Asaltamontes/)).toBeNull()

    const next = screen.getByRole('region', { name: 'Próxima quedada' })
    expect(next).toHaveTextContent('Tarjeta Monte Alba')
    expect(next).not.toHaveTextContent('Galiñeiro')
    expect(location.compareDocumentPosition(next) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(screen.getByText('Últimas quedadas')).toBeInTheDocument()
  })

  it('without an upcoming event there is no block about it, only the past ones (Yago, PR 456)', () => {
    open('MEMBER', {}, [], [{ id: 'e0', title: 'Castrove' }])
    expect(screen.queryByRole('region', { name: 'Próxima quedada' })).toBeNull()
    expect(screen.queryByText('Aún no hay quedadas.')).toBeNull()
    expect(screen.queryByText(/a la vista/)).toBeNull()
    expect(screen.queryByRole('link', { name: '¿Organizas la próxima?' })).toBeNull()
  })

  it('with no events at all, upcoming or past, one line instead of a gap (T114, C-3)', () => {
    open(null)
    expect(screen.getByText('Aún no hay quedadas.')).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Próxima quedada' })).toBeNull()
  })

  it('the counter says it counts the upcoming events, as the list below (T114, C-2)', () => {
    open('MEMBER', {}, [{ id: 'e1', title: 'Monte Alba' }], [{ id: 'e0', title: 'Castrove' }])
    const counter = screen.getByText('Próximas').closest('.pf-stat')
    expect(counter).toHaveTextContent('1Próximas')
    expect(screen.queryByText('Quedadas')).toBeNull()
  })

  it('without a city there is no location line', () => {
    open(null, { captains: [] })
    expect(document.querySelector('.cp-location')).toBeNull()
  })
})

describe('CommunityProfileDetail captains (Yago, PR 456)', () => {
  const header = () => screen.getByRole('link', { name: /^Capitana/ })
  const actionsAfter = (node) => Boolean(node.compareDocumentPosition(screen.getByRole('button', { name: 'Salir de la comunidad' }))
    & Node.DOCUMENT_POSITION_FOLLOWING)

  it('one captain: her name above the member button, opening her profile', () => {
    open('MEMBER', { captains: [{ username: 'irene', fullName: 'Irene Pazos', role: 'OWNER' }] })
    expect(header()).toHaveTextContent('Capitana: Irene')
    expect(header()).toHaveAttribute('href', '/users/irene')
    expect(actionsAfter(header())).toBe(true)
  })

  it('speaks English when the interface is in English (T131)', () => {
    i18n.changeLanguage('en')
    open('MEMBER', { captains: [{ username: 'irene', fullName: 'Irene Pazos', role: 'OWNER' }, { username: 'bea', fullName: null, role: 'MODERATOR' }] })
    expect(screen.getByRole('link', { name: /^Captains/ })).toHaveTextContent('Captains: Irene and bea')
    expect(screen.getByText('Members')).toBeInTheDocument()
    expect(screen.getByText('Upcoming')).toBeInTheDocument()
  })

  it('two captains: both names; several: two names and how many more, opening the members screen', () => {
    const captains = [
      { username: 'irene', fullName: 'Irene Pazos', role: 'OWNER' },
      { username: 'bea', fullName: null, role: 'MODERATOR' },
      { username: 'sara', fullName: 'Sara', role: 'MODERATOR' },
      { username: 'luz', fullName: 'Luz', role: 'MODERATOR' },
    ]
    open('MEMBER', { captains: captains.slice(0, 2) })
    expect(header()).toHaveTextContent('Capitanas: Irene y bea')
    cleanup()

    open('MEMBER', { captains })
    expect(header()).toHaveTextContent('Capitanas: Irene, bea y 2 más')
    expect(header().querySelectorAll('.cp-captains__avatar')).toHaveLength(2)
    fireEvent.click(header())
    expect(screen.getByText('Pantalla de miembros')).toBeInTheDocument()
  })

  it('without captains (an outsider of a private community) there is no line', () => {
    open(null, { captains: [] })
    expect(screen.queryByRole('link', { name: /^Capitana/ })).toBeNull()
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

describe('CommunityProfileDetail without network (T127)', () => {
  const failWith = (state) => {
    useSearchSection.mockReturnValue({ items: [], loading: false, error: null, hasMore: false })
    useCommunityDetail.mockReturnValue({ community: null, setCommunity: vi.fn(), loading: false, ...state })
    render(
      <MemoryRouter initialEntries={['/communities/cabras']}>
        <Routes><Route path="/communities/:slug" element={<CommunityProfileDetail />} /></Routes>
      </MemoryRouter>,
    )
  }

  it('shows the connection notice and retries', () => {
    const refetch = vi.fn()
    failWith({ error: 'Failed to fetch', offline: true, refetch })
    expect(screen.getByText('No se ha podido cargar la comunidad')).toBeInTheDocument()
    expect(screen.queryByText('Failed to fetch')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(refetch).toHaveBeenCalled()
  })

  it('a 404 keeps saying so, with no connection notice', () => {
    failWith({ error: 'Comunidad no encontrada', offline: false, refetch: vi.fn() })
    expect(screen.getByText('Comunidad no encontrada')).toBeInTheDocument()
    expect(screen.queryByText('Revisa tu conexión e inténtalo de nuevo.')).toBeNull()
  })
})
