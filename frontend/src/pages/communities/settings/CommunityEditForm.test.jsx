import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import CommunityEditForm from './CommunityEditForm.jsx'
import { updateCommunityRequest } from '../../../features/communities/services/communities.service'

vi.mock('../../../features/communities/services/communities.service', () => ({ updateCommunityRequest: vi.fn() }))
vi.mock('../../../features/communities/services/zones.service.js', () => ({
  getZonesRequest: vi.fn().mockResolvedValue([{ slug: 'madeira', name: 'Madeira', country: 'PT' }, { slug: 'vigo', name: 'Vigo', country: 'ES' }]),
  getZoneCommunitiesRequest: vi.fn(),
  requestZoneRequest: vi.fn(),
}))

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

  it('a captain moves it to another zone; only that is sent (T82)', async () => {
    updateCommunityRequest.mockResolvedValue({ ...community, role: 'MODERATOR', zone: { slug: 'madeira', name: 'Madeira' } })
    render(<CommunityEditForm community={{ ...community, role: 'MODERATOR', zone: { slug: 'vigo', name: 'Vigo', country: 'ES' } }} />)
    await screen.findByRole('option', { name: 'Madeira' })
    expect(screen.getByLabelText('Zona')).toHaveValue('vigo')
    expect(screen.queryByText('Sin zona no sale en las recomendaciones.')).toBeNull()
    fireEvent.change(screen.getByLabelText('Zona'), { target: { value: 'madeira' } })
    fireEvent.click(screen.getByRole('button', { name: 'Guardar cambios' }))
    await waitFor(() => expect(updateCommunityRequest).toHaveBeenCalledWith('c1', { zone: 'madeira' }))
  })

  it('an old community without zone is told why to pick one', async () => {
    render(<CommunityEditForm community={{ ...community, zone: null }} />)
    expect(screen.getByText('Sin zona no sale en las recomendaciones.')).toBeInTheDocument()
    await screen.findByRole('option', { name: 'Vigo' })
    expect(screen.getByLabelText('Zona')).toHaveValue('')
  })
})
