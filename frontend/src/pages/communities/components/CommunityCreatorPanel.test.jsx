import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../../shared/ui/ImageUploader.jsx', () => ({
  default: ({ value, onChange, tapToChoose }) => (
    <button type="button" data-tap={String(Boolean(tapToChoose))} data-value={value}
      onClick={() => onChange('/media/community-cover/abc/medium.jpg', 'abc')}>
      subir portada
    </button>
  ),
}))
vi.mock('../../../features/communities/services/places.service.js', async (orig) => ({
  ...(await orig()),
  getNearbyCommunitiesRequest: vi.fn(),
}))
vi.mock('../../../features/events/services/places.service.js', () => ({ searchPlaces: vi.fn(), zoneAt: vi.fn() }))
vi.mock('../../../features/events/hooks/useHomeArea.js', () => ({ useHomeArea: () => ({ latitude: 42.24, longitude: -8.72 }) }))
vi.mock('../../../features/communities/services/communities.service', () => ({
  joinCommunityRequest: vi.fn(),
  leaveCommunityRequest: vi.fn(),
}))

import CommunityCreatorPanel from './CommunityCreatorPanel.jsx'
import { getNearbyCommunitiesRequest } from '../../../features/communities/services/places.service.js'
import { searchPlaces } from '../../../features/events/services/places.service.js'

const VIGO = { id: 'R1', name: 'Vigo', detail: 'Galicia, España', city: 'Vigo', province: 'Pontevedra', country: 'ES', latitude: 42.2406, longitude: -8.7207 }
const OFFICIAL = { id: 'c1', slug: 'asaltamontes-vigo', name: 'Asaltamontes Vigo', verified: true, memberCount: 120, visibility: 'PUBLIC', role: null }

const renderPanel = ({ onSubmitCommunity = vi.fn(), onClose = vi.fn() } = {}) => render(
  <MemoryRouter>
    <CommunityCreatorPanel creatingCommunity={false} onClose={onClose} onSubmitCommunity={onSubmitCommunity} />
  </MemoryRouter>,
)

const fillFirstScreen = (name = 'Trail Vigo') => {
  fireEvent.change(screen.getByLabelText('Nombre de la comunidad'), { target: { value: name } })
  fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
}

const pickVigo = async () => {
  fireEvent.change(screen.getByLabelText('Lugar'), { target: { value: 'Vig' } })
  fireEvent.click(await screen.findByRole('option', { name: /Vigo/ }))
}

describe('CommunityCreatorPanel (D-081)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    searchPlaces.mockResolvedValue([VIGO])
    getNearbyCommunitiesRequest.mockResolvedValue([])
  })

  it('first screen: the picture on top, then name and description; the place comes after', () => {
    renderPanel()
    const form = screen.getByLabelText('Nombre de la comunidad').closest('form')
    // The bars of «Crear quedada» on top, then the picture
    expect(form.children[0]).toBe(screen.getByRole('navigation', { name: 'Pasos' }))
    expect(form.children[1]).toBe(screen.getByText('subir portada'))
    expect(screen.getByText('subir portada')).toHaveAttribute('data-tap', 'true')
    expect(screen.queryByLabelText('Lugar')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Crear comunidad' })).toBeNull()
  })

  it('does not continue without a name, neither with «Siguiente» nor with the second bar', () => {
    renderPanel()
    fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
    expect(screen.getByText('El nombre de la comunidad es requerido.')).toBeInTheDocument()
    expect(screen.getByLabelText('Nombre de la comunidad')).toHaveFocus()
    fireEvent.click(screen.getByRole('button', { name: /^Paso 2:/ }))
    expect(screen.queryByLabelText('Lugar')).toBeNull()
  })

  it('has the guided structure of «Crear quedada»: two bars, lit up to the current step, and the button fixed below', () => {
    renderPanel()
    const bars = screen.getAllByRole('button', { name: /^Paso \d:/ })
    expect(bars).toHaveLength(2)
    expect(bars[0]).toHaveAttribute('aria-current', 'step')
    expect(bars[1]).not.toHaveClass('step-bars__bar--on')
    expect(screen.getByRole('button', { name: 'Siguiente' }).closest('.step-actions')).not.toBeNull()

    fillFirstScreen('Trail Vigo')
    expect(screen.getByRole('button', { name: /^Paso 2:/ })).toHaveAttribute('aria-current', 'step')
    expect(screen.getByRole('button', { name: /^Paso 1:/ })).toHaveClass('step-bars__bar--on')
    expect(screen.getByRole('button', { name: 'Crear comunidad' }).closest('.step-actions')).not.toBeNull()

    // The first bar takes her back with what she wrote
    fireEvent.click(screen.getByRole('button', { name: /^Paso 1:/ }))
    expect(screen.getByLabelText('Nombre de la comunidad')).toHaveValue('Trail Vigo')
  })

  it('Enter in the first step moves on, as «Siguiente» does, without creating', () => {
    const onSubmitCommunity = vi.fn()
    renderPanel({ onSubmitCommunity })
    fireEvent.change(screen.getByLabelText('Nombre de la comunidad'), { target: { value: 'Trail Vigo' } })
    fireEvent.submit(screen.getByLabelText('Nombre de la comunidad').closest('form'))
    expect(screen.getByLabelText('Lugar')).toBeInTheDocument()
    expect(onSubmitCommunity).not.toHaveBeenCalled()
  })

  it('searches towns near her zone, and sends the place with the uploaded media id, never a free URL', async () => {
    const onSubmitCommunity = vi.fn().mockResolvedValue(undefined)
    renderPanel({ onSubmitCommunity })
    fireEvent.click(screen.getByText('subir portada'))
    fillFirstScreen('Trail Vigo')

    await pickVigo()
    expect(searchPlaces).toHaveBeenCalledWith('Vig', expect.objectContaining({ layer: 'city', near: { latitude: 42.24, longitude: -8.72 } }))
    expect(screen.getByText('Pontevedra · ES')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Crear comunidad' }))

    await waitFor(() => expect(onSubmitCommunity).toHaveBeenCalled())
    const payload = onSubmitCommunity.mock.calls[0][0]
    expect(payload).toEqual({
      name: 'Trail Vigo', description: null, coverMediaId: 'abc',
      place: { name: 'Vigo', province: 'Pontevedra', country: 'ES', latitude: 42.2406, longitude: -8.7207 },
    })
    expect(payload).not.toHaveProperty('imageUrl')
  })

  it('does not create without a place', async () => {
    const onSubmitCommunity = vi.fn()
    renderPanel({ onSubmitCommunity })
    fillFirstScreen()
    fireEvent.click(screen.getByRole('button', { name: 'Crear comunidad' }))
    expect(await screen.findByText('Elige el lugar de la comunidad.')).toBeInTheDocument()
    expect(onSubmitCommunity).not.toHaveBeenCalled()
  })

  it('shows the communities near the place, to join one, without blocking creating another (D-064.3)', async () => {
    getNearbyCommunitiesRequest.mockResolvedValue([OFFICIAL, { ...OFFICIAL, id: 'c2', slug: 'otra', name: 'Otra', verified: false }])
    renderPanel()
    fillFirstScreen()
    await pickVigo()

    expect(await screen.findByRole('heading', { name: 'Comunidades cerca' })).toBeInTheDocument()
    expect(getNearbyCommunitiesRequest).toHaveBeenCalledWith(expect.objectContaining({ latitude: 42.2406, longitude: -8.7207 }))
    expect(screen.getAllByRole('button', { name: 'Unirse a la comunidad' })[0]).toHaveTextContent('Unirme')
    expect(screen.getByRole('button', { name: 'Crear comunidad' })).toBeEnabled()
    expect(screen.queryByText(/Crear otra igualmente/)).toBeNull()
  })

  it('a failure looking for communities never blocks creating one', async () => {
    getNearbyCommunitiesRequest.mockRejectedValue(new Error('boom'))
    const onSubmitCommunity = vi.fn().mockResolvedValue(undefined)
    renderPanel({ onSubmitCommunity })
    fillFirstScreen()
    await pickVigo()
    await waitFor(() => expect(screen.queryByLabelText('Buscando comunidades cerca')).toBeNull())
    fireEvent.click(screen.getByRole('button', { name: 'Crear comunidad' }))
    await waitFor(() => expect(onSubmitCommunity).toHaveBeenCalled())
  })

  it('going back to the first screen keeps what she wrote, and the place too', async () => {
    const onClose = vi.fn()
    renderPanel({ onClose })
    fireEvent.click(screen.getByText('subir portada'))
    fireEvent.change(screen.getByLabelText('Descripción (opcional)'), { target: { value: 'Salimos los domingos' } })
    fillFirstScreen('Trail Vigo')
    await pickVigo()

    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    expect(onClose).not.toHaveBeenCalled()
    expect(screen.getByLabelText('Nombre de la comunidad')).toHaveValue('Trail Vigo')
    expect(screen.getByLabelText('Descripción (opcional)')).toHaveValue('Salimos los domingos')
    expect(screen.getByText('subir portada')).toHaveAttribute('data-value', '/media/community-cover/abc/medium.jpg')

    fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
    expect(screen.getByLabelText('Lugar')).toHaveValue('Vigo')

    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    expect(onClose).toHaveBeenCalled()
  })

  it('typing over the place drops it until another one is picked', async () => {
    const onSubmitCommunity = vi.fn()
    renderPanel({ onSubmitCommunity })
    fillFirstScreen()
    await pickVigo()
    fireEvent.change(screen.getByLabelText('Lugar'), { target: { value: 'Vigo centro' } })
    fireEvent.click(screen.getByRole('button', { name: 'Crear comunidad' }))
    expect(await screen.findByText('Elige el lugar de la comunidad.')).toBeInTheDocument()
    expect(onSubmitCommunity).not.toHaveBeenCalled()
  })
})
