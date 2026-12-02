import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const updateUserProfile = vi.fn()
vi.mock('../../features/users/hooks/useUserProfile', () => ({
  useUserProfile: () => ({ loading: false, updateUserProfile, userProfile: { fullName: 'Ana', username: 'ana', bio: '', city: 'Vigo' } }),
}))
vi.mock('../../features/events/services/places.service.js', () => ({ locateCity: vi.fn() }))
vi.mock('../../features/users/services/users.service.js', () => ({ setHomeZoneRequest: vi.fn() }))
vi.mock('../../shared/ui/AvatarUploader.jsx', () => ({ default: () => null }))

import { locateCity } from '../../features/events/services/places.service.js'
import { setHomeZoneRequest } from '../../features/users/services/users.service.js'
import EditProfile from './EditProfile.jsx'

beforeEach(() => {
  vi.clearAllMocks()
  updateUserProfile.mockResolvedValue({})
})

const renderPage = () => render(<MemoryRouter><EditProfile /></MemoryRouter>)

describe('EditProfile, «Tu zona» (T59b)', () => {
  it('saves the centre of a city typed by hand as her zone', async () => {
    locateCity.mockResolvedValue({ latitude: 42.34, longitude: -7.86 })
    renderPage()
    fireEvent.change(screen.getByLabelText('Tu zona'), { target: { value: 'Ourense' } })
    fireEvent.click(screen.getByRole('button', { name: 'Guardar cambios' }))
    await waitFor(() => expect(setHomeZoneRequest).toHaveBeenCalledWith({ city: 'Ourense', latitude: 42.34, longitude: -7.86 }))
    expect(updateUserProfile).toHaveBeenCalledWith({ city: 'Ourense' })
  })

  it('does not touch the zone when the city did not change', async () => {
    renderPage()
    fireEvent.change(screen.getByLabelText('Biografía'), { target: { value: 'Trail' } })
    fireEvent.click(screen.getByRole('button', { name: 'Guardar cambios' }))
    await waitFor(() => expect(updateUserProfile).toHaveBeenCalled())
    expect(locateCity).not.toHaveBeenCalled()
    expect(setHomeZoneRequest).not.toHaveBeenCalled()
  })

  it('keeps the city when its centre cannot be found', async () => {
    locateCity.mockRejectedValue(new Error('Photon caído'))
    renderPage()
    fireEvent.change(screen.getByLabelText('Tu zona'), { target: { value: 'Ourense' } })
    fireEvent.click(screen.getByRole('button', { name: 'Guardar cambios' }))
    await waitFor(() => expect(locateCity).toHaveBeenCalled())
    expect(updateUserProfile).toHaveBeenCalledWith({ city: 'Ourense' })
    expect(setHomeZoneRequest).not.toHaveBeenCalled()
  })
})
