import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../../shared/ui/ImageUploader.jsx', () => ({
  default: ({ onChange, tapToChoose }) => (
    <button type="button" data-tap={String(Boolean(tapToChoose))} onClick={() => onChange('/media/community-cover/abc/medium.jpg', 'abc')}>
      subir portada
    </button>
  ),
}))
vi.mock('../../../features/communities/services/zones.service.js', () => ({
  getZonesRequest: vi.fn(),
  getZoneCommunitiesRequest: vi.fn(),
  requestZoneRequest: vi.fn(),
}))
vi.mock('../../../features/communities/services/communities.service', () => ({
  joinCommunityRequest: vi.fn(),
  leaveCommunityRequest: vi.fn(),
}))

import CommunityCreatorPanel from './CommunityCreatorPanel.jsx'
import {
  getZoneCommunitiesRequest,
  getZonesRequest,
  requestZoneRequest,
} from '../../../features/communities/services/zones.service.js'

const ZONES = [{ slug: 'madeira', name: 'Madeira', country: 'PT' }, { slug: 'vigo', name: 'Vigo', country: 'ES' }]
const OFFICIAL = { id: 'c1', slug: 'asaltamontes-vigo', name: 'Asaltamontes Vigo', verified: true, memberCount: 120, visibility: 'PUBLIC', role: null }

const renderPanel = (onSubmitCommunity = vi.fn()) => render(
  <MemoryRouter>
    <CommunityCreatorPanel creatingCommunity={false} onClose={vi.fn()} onSubmitCommunity={onSubmitCommunity} />
  </MemoryRouter>,
)

const pickZone = async (slug) => {
  await waitFor(() => expect(screen.getByRole('option', { name: 'Vigo' })).toBeInTheDocument())
  fireEvent.change(screen.getByLabelText('Zona'), { target: { value: slug } })
}

describe('CommunityCreatorPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getZonesRequest.mockResolvedValue(ZONES)
    getZoneCommunitiesRequest.mockResolvedValue([])
  })

  it('asks for the zone first: nothing else until she picks one', async () => {
    renderPanel()
    await waitFor(() => expect(screen.getByRole('option', { name: 'Vigo' })).toBeInTheDocument())
    expect(screen.queryByLabelText('Nombre de la comunidad')).toBeNull()
    await pickZone('madeira')
    expect(await screen.findByLabelText('Nombre de la comunidad')).toBeInTheDocument()
    expect(getZoneCommunitiesRequest).toHaveBeenCalledWith('madeira')
  })

  it('sends the zone and the uploaded media id as coverMediaId, never a free URL', async () => {
    const onSubmitCommunity = vi.fn().mockResolvedValue(undefined)
    renderPanel(onSubmitCommunity)
    await pickZone('vigo')

    fireEvent.change(await screen.findByLabelText('Nombre de la comunidad'), { target: { value: 'Trail Madrid' } })
    fireEvent.click(screen.getByText('subir portada'))
    fireEvent.submit(screen.getByLabelText('Nombre de la comunidad').closest('form'))

    await waitFor(() => expect(onSubmitCommunity).toHaveBeenCalled())
    const payload = onSubmitCommunity.mock.calls[0][0]
    expect(payload).toEqual({ name: 'Trail Madrid', description: null, coverMediaId: 'abc', zone: 'vigo' })
    expect(payload).not.toHaveProperty('imageUrl')
  })

  it('the form starts with the picture to tap, as in the group creator, and then the information', async () => {
    renderPanel()
    await pickZone('vigo')
    const form = (await screen.findByLabelText('Nombre de la comunidad')).closest('form')
    expect(form.firstElementChild).toBe(screen.getByText('subir portada'))
    expect(screen.getByText('subir portada')).toHaveAttribute('data-tap', 'true')
  })

  it('offers to join the official community of the zone before creating another (D-064.3)', async () => {
    getZoneCommunitiesRequest.mockResolvedValue([OFFICIAL])
    renderPanel()
    await pickZone('vigo')

    expect(await screen.findByText('Ya existe Asaltamontes Vigo (oficial). ¿Quieres unirte?')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Unirse a la comunidad' })).toHaveTextContent('Unirme')
    expect(screen.queryByLabelText('Nombre de la comunidad')).toBeNull()

    fireEvent.click(screen.getByRole('button', { name: 'Crear otra igualmente' }))
    expect(screen.getByLabelText('Nombre de la comunidad')).toBeInTheDocument()
    expect(screen.queryByText(/Ya existe/)).toBeNull()
  })

  it('with several, asks about all of them', async () => {
    getZoneCommunitiesRequest.mockResolvedValue([OFFICIAL, { ...OFFICIAL, id: 'c2', slug: 'otra', name: 'Otra', verified: false }])
    renderPanel()
    await pickZone('vigo')
    expect(await screen.findByText('Ya hay comunidades en esta zona. ¿Quieres unirte a una?')).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: 'Unirse a la comunidad' })).toHaveLength(2)
  })

  it('a failure looking for communities never blocks creating one', async () => {
    getZoneCommunitiesRequest.mockRejectedValue(new Error('boom'))
    renderPanel()
    await pickZone('vigo')
    expect(await screen.findByLabelText('Nombre de la comunidad')).toBeInTheDocument()
  })

  it('«Mi zona no está» sends the request for the panel', async () => {
    requestZoneRequest.mockResolvedValue(undefined)
    renderPanel()
    fireEvent.click(await screen.findByRole('button', { name: 'Mi zona no está' }))
    fireEvent.change(screen.getByLabelText('¿Cuál es tu zona?'), { target: { value: 'Ourense' } })
    fireEvent.click(screen.getByRole('button', { name: 'Pedir zona' }))
    expect(await screen.findByText('Petición enviada.')).toBeInTheDocument()
    expect(requestZoneRequest).toHaveBeenCalledWith('Ourense')
  })
})
