import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../features/communities/services/communities.service.js', () => ({ createCommunityRequest: vi.fn() }))
vi.mock('../../features/communities/services/places.service.js', async (orig) => ({
  ...(await orig()),
  getNearbyCommunitiesRequest: vi.fn().mockResolvedValue([]),
}))
vi.mock('../../features/events/services/places.service.js', () => ({
  searchPlaces: vi.fn().mockResolvedValue([{ id: 'R1', name: 'Vigo', detail: 'Galicia', city: 'Vigo', province: 'Pontevedra', country: 'ES', latitude: 42.24, longitude: -8.72 }]),
  zoneAt: vi.fn(),
}))
vi.mock('../../features/events/hooks/useHomeArea.js', () => ({ useHomeArea: () => null }))
const navigate = vi.hoisted(() => vi.fn())
vi.mock('react-router-dom', async (orig) => ({ ...(await orig()), useNavigate: () => navigate }))

import CommunityCreate from './CommunityCreate.jsx'
import { createCommunityRequest } from '../../features/communities/services/communities.service.js'

const renderPage = () => render(<MemoryRouter initialEntries={["/communities", "/communities/new"]}><CommunityCreate /></MemoryRouter>)

const nameItAndPickVigo = async (name) => {
  fireEvent.change(screen.getByLabelText(/Nombre/), { target: { value: name } })
  fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
  fireEvent.change(screen.getByLabelText('Lugar'), { target: { value: 'Vigo' } })
  fireEvent.click(await screen.findByRole('option', { name: /Vigo/ }))
}

describe('CommunityCreate (/communities/new)', () => {
  beforeEach(() => vi.clearAllMocks())

  it('goes straight into the community she has just created, with no notice', async () => {
    createCommunityRequest.mockResolvedValue({ id: 'c9', slug: 'nueva', name: 'Nueva' })
    renderPage()
    await nameItAndPickVigo('Nueva')
    fireEvent.click(screen.getByRole('button', { name: 'Crear comunidad' }))
    await waitFor(() => expect(navigate).toHaveBeenCalledWith('/communities/nueva', { replace: true }))
    expect(screen.queryByRole('status')).toBeNull()
  })

  it('shows the failure in place and stays on the form', async () => {
    createCommunityRequest.mockRejectedValue(new Error('Ya existe una comunidad con ese nombre'))
    renderPage()
    await nameItAndPickVigo('Nueva')
    fireEvent.click(screen.getByRole('button', { name: 'Crear comunidad' }))
    expect(await screen.findByText('Ya existe una comunidad con ese nombre')).toBeInTheDocument()
    expect(navigate).not.toHaveBeenCalled()
  })

  it('goes back with the arrow (to where she came from)', () => {
    renderPage()
    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    expect(navigate).toHaveBeenCalledWith(-1)
  })
})
