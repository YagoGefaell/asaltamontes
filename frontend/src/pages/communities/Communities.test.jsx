import { render, screen, fireEvent, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../features/communities/services/communities.service.js', () => ({
  getMyCommunitiesRequest: vi.fn(),
  getPendingCommunitiesRequest: vi.fn(),
  getCommunitiesRequest: vi.fn(),
  getRecommendedCommunitiesRequest: vi.fn(),
}))
vi.mock('../../shared/components/CommunityJoinButton', () => ({ default: () => <button type="button">Unirse</button> }))
vi.mock('../../shared/components/CommunityRequestButton', () => ({
  default: ({ joinRequested }) => <button type="button">{joinRequested ? 'Solicitud enviada' : 'Solicitar unirse'}</button>,
}))
const navigate = vi.hoisted(() => vi.fn())
vi.mock('react-router-dom', async (orig) => ({ ...(await orig()), useNavigate: () => navigate }))

import Communities from './Communities.jsx'
import { UserProfileContext } from '../../features/users/hooks/user.context'
import { AuthContext } from '../../features/auth/hooks/auth.context'
import {
  getMyCommunitiesRequest,
  getPendingCommunitiesRequest,
  getCommunitiesRequest,
  getRecommendedCommunitiesRequest,
} from '../../features/communities/services/communities.service.js'
import i18n from '../../i18n/index.js'

const page = (items, hasMore = false) => ({ items, hasMore })
const community = (over = {}) => ({
  id: 'c1', name: 'Trail Vigo', slug: 'trail-vigo', role: 'MEMBER', memberCount: 4, imageUrl: null,
  nextEvent: null,
  ...over,
})

function renderPage(profile = { city: 'Vigo' }, homeZone = null) {
  return render(
    <MemoryRouter>
      <AuthContext.Provider value={{ currentUser: { username: 'ana', homeZone } }}>
        <UserProfileContext.Provider value={{ userProfile: profile, setUserProfile: vi.fn(), loading: false }}>
          <Communities />
        </UserProfileContext.Provider>
      </AuthContext.Provider>
    </MemoryRouter>,
  )
}

describe('Communities: tus comunidades (T29i)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getMyCommunitiesRequest.mockResolvedValue(page([]))
    getPendingCommunitiesRequest.mockResolvedValue({ toApprove: [], mine: [] })
    getCommunitiesRequest.mockResolvedValue(page([]))
    getRecommendedCommunitiesRequest.mockResolvedValue({ items: [] })
  })

  it('shows skeleton rows while loading', () => {
    getMyCommunitiesRequest.mockReturnValue(new Promise(() => {}))
    renderPage()
    expect(screen.getAllByTestId('community-skeleton').length).toBeGreaterThan(0)
  })

  it('shows the error with a retry button', async () => {
    getMyCommunitiesRequest.mockRejectedValueOnce(new Error('Error obteniendo tus comunidades'))
    renderPage()
    expect(await screen.findByRole('alert')).toHaveTextContent('Error obteniendo tus comunidades')
    getMyCommunitiesRequest.mockResolvedValueOnce(page([community()]))
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('Trail Vigo')).toBeInTheDocument()
  })

  it('without network shows the connection notice and retries (T127)', async () => {
    getMyCommunitiesRequest.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    renderPage()
    expect(await screen.findByText('No se han podido cargar tus comunidades')).toBeInTheDocument()
    expect(screen.getByText('Revisa tu conexión e inténtalo de nuevo.')).toBeInTheDocument()
    expect(screen.queryByText('Failed to fetch')).toBeNull()
    getMyCommunitiesRequest.mockResolvedValueOnce(page([community()]))
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('Trail Vigo')).toBeInTheDocument()
  })

  it('lists each community with its next meetup, or its members, and no chat (T65c)', async () => {
    getMyCommunitiesRequest.mockResolvedValue(page([
      community({ nextEvent: { id: 'e1', title: 'Tirada larga', startsAt: '2030-05-04T08:00:00Z', timezone: 'Europe/Madrid' } }),
      community({ id: 'c2', name: 'Trail Lugo', slug: 'trail-lugo', memberCount: 1 }),
    ]))
    renderPage()
    const link = await screen.findByRole('link', { name: /Trail Vigo/ })
    expect(link).toHaveAttribute('href', '/communities/trail-vigo')
    expect(link).toHaveTextContent('Próxima quedada')
    expect(screen.getByRole('link', { name: /Trail Lugo/ })).toHaveTextContent('1 miembro')
    // The community chats are archived: no chat button nor preview in the list
    expect(screen.queryByRole('button', { name: /Abrir el chat/ })).not.toBeInTheDocument()
    // T29v: no "Tus comunidades" title over the list
    expect(screen.queryByRole('heading', { name: 'Tus comunidades' })).not.toBeInTheDocument()
  })

  it('speaks English when the interface is in English (T131)', async () => {
    i18n.changeLanguage('en')
    getMyCommunitiesRequest.mockResolvedValue(page([
      community({ nextEvent: { id: 'e1', title: 'Tirada larga', startsAt: '2030-05-04T08:00:00Z', timezone: 'Europe/Madrid' } }),
      community({ id: 'c2', name: 'Trail Lugo', slug: 'trail-lugo', memberCount: 1 }),
    ]))
    renderPage()
    expect(await screen.findByRole('link', { name: /Trail Vigo/ })).toHaveTextContent('Next meetup')
    expect(screen.getByRole('link', { name: /Trail Lugo/ })).toHaveTextContent('1 member')
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Communities')
    expect(screen.getByRole('link', { name: 'Create community' })).toHaveAttribute('href', '/communities/new')
  })

  it('hides Pendiente when there is nothing pending', async () => {
    getMyCommunitiesRequest.mockResolvedValue(page([community()]))
    renderPage()
    await screen.findByText('Trail Vigo')
    expect(screen.queryByText('Pendiente')).not.toBeInTheDocument()
  })

  it('links the pending items: requests to approve and her own', async () => {
    getMyCommunitiesRequest.mockResolvedValue(page([community()]))
    getPendingCommunitiesRequest.mockResolvedValue({
      toApprove: [{ community: { id: 'p1', name: 'Privada', slug: 'privada' }, pendingCount: 2 }],
      mine: [{ id: 'r1', community: { id: 'p2', name: 'Otra', slug: 'otra' } }],
    })
    renderPage()
    expect(await screen.findByText('2 solicitudes por aprobar')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Privada/ })).toHaveAttribute('href', '/communities/privada/settings/requests')
    expect(screen.getByRole('link', { name: /Otra/ })).toHaveAttribute('href', '/communities/otra')
    expect(screen.getByText('Tu solicitud está esperando respuesta')).toBeInTheDocument()
  })

  it('keeps working if the pending request fails', async () => {
    getMyCommunitiesRequest.mockResolvedValue(page([community()]))
    getPendingCommunitiesRequest.mockRejectedValue(new Error('boom'))
    renderPage()
    expect(await screen.findByText('Trail Vigo')).toBeInTheDocument()
  })

  it('has the search in the header (T63) and no filters', async () => {
    getMyCommunitiesRequest.mockResolvedValue(page([community()]))
    renderPage()
    await screen.findByText('Trail Vigo')
    expect(screen.queryByRole('link', { name: /Descubrir/ })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Buscar' })).toHaveAttribute('href', '/search')
    expect(screen.getByRole('link', { name: 'Crear comunidad' })).toHaveAttribute('href', '/communities/new')
    expect(screen.queryByRole('button', { name: /Filtros/ })).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Provincia')).not.toBeInTheDocument()
  })

  it('with none: text-only empty state and suggestions from her profile city', async () => {
    getCommunitiesRequest.mockResolvedValue(page([
      { id: 's1', name: 'Cabras de Vigo', slug: 'cabras', role: null, memberCount: 9, city: 'Vigo', visibility: 'PUBLIC' },
      { id: 's2', name: 'Ya soy miembro', slug: 'miembro', role: 'MEMBER', memberCount: 3, city: 'Vigo', visibility: 'PUBLIC' },
    ]))
    renderPage({ city: 'Vigo' })
    expect(await screen.findByText(/Aún no estás en ninguna comunidad\./)).toBeInTheDocument()
    expect(await screen.findByText('Cabras de Vigo')).toBeInTheDocument()
    expect(screen.queryByText('Ya soy miembro')).not.toBeInTheDocument()
    expect(getCommunitiesRequest).toHaveBeenCalledWith({ city: 'Vigo' })
    // T29v: only the + of the header creates; the empty state is just text
    expect(screen.getByRole('link', { name: 'Crear comunidad' })).toHaveAttribute('href', '/communities/new')
    expect(screen.queryByRole('button', { name: 'Crear comunidad' })).not.toBeInTheDocument()
  })

  it('a private suggestion already asked to join says so after reloading (BUG-102)', async () => {
    getCommunitiesRequest.mockResolvedValue(page([
      { id: 'p1', name: 'Club privado', slug: 'club', role: null, memberCount: 9, city: 'Vigo', visibility: 'PRIVATE', joinRequested: true },
      { id: 'p2', name: 'Otro privado', slug: 'otro', role: null, memberCount: 4, city: 'Vigo', visibility: 'PRIVATE', joinRequested: false },
    ]))
    renderPage({ city: 'Vigo' })
    await screen.findByText('Club privado')
    expect(screen.getByRole('button', { name: 'Solicitud enviada' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Solicitar unirse' })).toBeInTheDocument()
  })

  it('with none: one line that leads to the verified community of her zone (T86b, D-069)', async () => {
    getRecommendedCommunitiesRequest.mockResolvedValue({ items: [
      { id: 'r1', name: 'Trail Vigo', slug: 'trail-vigo', city: 'Vigo', verified: false },
      { id: 'r2', name: 'Asaltamontes Vigo', slug: 'asaltamontes-vigo', city: 'Vigo', verified: true },
    ] })
    renderPage({ city: 'Vigo' }, { city: 'Vigo' })

    const link = await screen.findByRole('link', { name: 'Únete a Asaltamontes Vigo' })
    expect(link).toHaveAttribute('href', '/communities/asaltamontes-vigo')
    expect(link.closest('p')).toHaveTextContent('Aún no estás en ninguna comunidad. Únete a Asaltamontes Vigo')
    expect(link.closest('p').querySelector('svg')).toBeNull()
  })

  it('with none and nothing to recommend: the line leads to the search (T86b)', async () => {
    renderPage({ city: '' })
    expect(await screen.findByRole('link', { name: 'Busca la tuya' })).toHaveAttribute('href', '/search')
  })

  it('with none and no city on the profile: no suggestions request', async () => {
    renderPage({ city: '' })
    await screen.findByText(/Aún no estás en ninguna comunidad\./)
    await waitFor(() => expect(getCommunitiesRequest).not.toHaveBeenCalled())
  })
})
