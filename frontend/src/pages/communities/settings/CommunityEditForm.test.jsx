import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import CommunityEditForm from './CommunityEditForm.jsx'
import { updateCommunityRequest } from '../../../features/communities/services/communities.service'

vi.mock('../../../features/communities/services/communities.service', () => ({ updateCommunityRequest: vi.fn() }))
vi.mock('../../../features/events/services/places.service.js', () => ({
  searchPlaces: vi.fn().mockResolvedValue([
    { id: 'R2', name: 'Funchal', detail: 'Madeira, Portugal', city: 'Funchal', province: 'Madeira', country: 'PT', latitude: 32.65, longitude: -16.91 },
  ]),
  zoneAt: vi.fn(),
}))
vi.mock('../../../features/events/hooks/useHomeArea.js', () => ({ useHomeArea: () => null }))

const VIGO = { name: 'Vigo', province: 'Pontevedra', country: 'ES', latitude: 42.24, longitude: -8.72 }

const community = { id: 'c1', name: 'Trail Vigo', role: 'OWNER', visibility: 'PUBLIC', imageUrl: '/media/community-cover/x/medium.jpg' }

describe('CommunityEditForm', () => {
  it('starts with the round picture to tap, as in the creator, before the data', () => {
    const { container } = render(
      
        <CommunityEditForm community={community} />
      ,
    )
    const picture = screen.getByRole('button', { name: 'Cambiar imagen: imagen de la comunidad' })
    expect(container.querySelector('form').firstElementChild).toBe(picture.closest('.image-uploader'))
    expect(picture.closest('.image-uploader')).toHaveClass('image-uploader--round', 'image-uploader--tap')
    expect(screen.queryByRole('heading', { name: 'Imagen' })).toBeNull()
  })

  it('warns about losing the seal under the name, only when the community is verified (T33b)', () => {
    const { rerender } = render(<CommunityEditForm community={community} />)
    expect(screen.queryByText(/dejará de estar verificada/)).toBeNull()
    rerender(<CommunityEditForm community={{ ...community, verified: true }} />)
    expect(screen.getByText('Si cambias el nombre, la comunidad dejará de estar verificada.')).toBeInTheDocument()
  })

  it('the owner decides who sees its events, and is told the programmed ones follow (T94, D-075)', async () => {
    updateCommunityRequest.mockResolvedValue({ ...community, eventVisibility: 'COMMUNITY' })
    render(<CommunityEditForm community={{ ...community, eventVisibility: 'PUBLIC' }} />)
    fireEvent.change(screen.getByLabelText('Quién ve sus quedadas'), { target: { value: 'COMMUNITY' } })
    expect(screen.getByText('También cambia las ya programadas.')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Guardar cambios' }))
    await waitFor(() => expect(updateCommunityRequest).toHaveBeenCalledWith('c1', { eventVisibility: 'COMMUNITY' }))
  })

  it('a moderator sees it but cannot change it', () => {
    render(<CommunityEditForm community={{ ...community, role: 'MODERATOR', eventVisibility: 'COMMUNITY' }} />)
    expect(screen.getByLabelText('Quién ve sus quedadas')).toBeDisabled()
  })

  it('with members-only events, the owner decides who may open one to everyone (T95)', async () => {
    updateCommunityRequest.mockResolvedValue({ ...community, eventVisibility: 'COMMUNITY', membersOpenEvents: true })
    const { rerender } = render(<CommunityEditForm community={{ ...community, eventVisibility: 'PUBLIC' }} />)
    expect(screen.queryByLabelText('Quién puede abrir una quedada a todas')).toBeNull()
    rerender(<CommunityEditForm key="c" community={{ ...community, eventVisibility: 'COMMUNITY', membersOpenEvents: false }} />)
    fireEvent.change(screen.getByLabelText('Quién puede abrir una quedada a todas'), { target: { value: 'MEMBERS' } })
    fireEvent.click(screen.getByRole('button', { name: 'Guardar cambios' }))
    await waitFor(() => expect(updateCommunityRequest).toHaveBeenLastCalledWith('c1', { membersOpenEvents: true }))
  })

  it('a captain changes its place with the same picker as when creating it; only that is sent (D-081)', async () => {
    updateCommunityRequest.mockResolvedValue({ ...community, role: 'MODERATOR' })
    render(<CommunityEditForm community={{ ...community, role: 'MODERATOR', place: VIGO, zone: { slug: 'vigo', name: 'Vigo' } }} />)
    expect(screen.getByLabelText('Lugar')).toHaveValue('Vigo')
    expect(screen.getByText('Pontevedra · ES')).toBeInTheDocument()
    expect(screen.queryByText('Sin lugar no sale en las recomendaciones.')).toBeNull()
    expect(screen.queryByLabelText('Zona')).toBeNull()
    fireEvent.change(screen.getByLabelText('Lugar'), { target: { value: 'Funch' } })
    fireEvent.click(await screen.findByRole('option', { name: /Funchal/ }))
    fireEvent.click(screen.getByRole('button', { name: 'Guardar cambios' }))
    await waitFor(() => expect(updateCommunityRequest).toHaveBeenCalledWith('c1', {
      place: { name: 'Funchal', province: 'Madeira', country: 'PT', latitude: 32.65, longitude: -16.91 },
    }))
  })

  it('an old community without place nor zone is told why to pick one; text alone is not a place', async () => {
    render(<CommunityEditForm community={{ ...community, city: 'Vigo', place: null, zone: null }} />)
    expect(screen.getByText('Sin lugar no sale en las recomendaciones.')).toBeInTheDocument()
    expect(screen.getByLabelText('Lugar')).toHaveValue('')
    fireEvent.change(screen.getByLabelText('Lugar'), { target: { value: 'Vigo' } })
    fireEvent.click(screen.getByRole('button', { name: 'Guardar cambios' }))
    expect(await screen.findByText('No has cambiado nada.')).toBeInTheDocument()
    expect(updateCommunityRequest).not.toHaveBeenCalled()
  })
})
