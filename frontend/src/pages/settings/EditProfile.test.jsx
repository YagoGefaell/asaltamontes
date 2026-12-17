import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const updateUserProfile = vi.fn()
const clearHomeZone = vi.fn()
vi.mock('../../features/users/hooks/useUserProfile', () => ({
  useUserProfile: () => ({ loading: false, updateUserProfile, clearHomeZone, userProfile: { fullName: 'Ana', username: 'ana', bio: '', city: 'Vigo' } }),
}))
vi.mock('../../features/events/services/places.service.js', () => ({ locateCity: vi.fn() }))
vi.mock('../../features/users/services/users.service.js', () => ({ setHomeZoneRequest: vi.fn() }))
vi.mock('../../shared/ui/AvatarUploader.jsx', () => ({ default: () => <button type="button">Elegir foto: foto de perfil</button> }))

import { locateCity } from '../../features/events/services/places.service.js'
import { setHomeZoneRequest } from '../../features/users/services/users.service.js'
import EditProfile from './EditProfile.jsx'

beforeEach(() => {
  vi.clearAllMocks()
  updateUserProfile.mockResolvedValue({})
})

const renderPage = (url = '/settings/profile') => render(
  <MemoryRouter initialEntries={[url]}>
    <Routes>
      <Route path="/settings/profile" element={<EditProfile />} />
      <Route path="/me" element={<p>Mi perfil</p>} />
    </Routes>
  </MemoryRouter>
)

const save = () => fireEvent.click(screen.getByRole('button', { name: 'Guardar cambios' }))

describe('EditProfile, when the server refuses the changes (BUG-197)', () => {
  it('shows the error under its field and stays on the form', async () => {
    updateUserProfile.mockRejectedValue(Object.assign(new Error('Username ya registrado'),
      { status: 409, errors: { username: 'Username ya registrado' } }))
    renderPage()
    fireEvent.change(screen.getByLabelText('Nombre de usuaria'), { target: { value: 'eva' } })
    save()
    expect(await screen.findByText('Username ya registrado')).toBeTruthy()
    expect(screen.queryByText('Mi perfil')).toBeNull()
    expect(updateUserProfile).toHaveBeenCalledWith({ username: 'eva' })
  })

  it('shows a general message when the failure is not about a field', async () => {
    updateUserProfile.mockRejectedValue(new Error('No hay conexión'))
    renderPage()
    fireEvent.change(screen.getByLabelText('Biografía'), { target: { value: 'Trail' } })
    save()
    expect(await screen.findByText('No hay conexión')).toBeTruthy()
    expect(screen.queryByText('Mi perfil')).toBeNull()
  })

  it('goes to her profile once saved', async () => {
    renderPage()
    fireEvent.change(screen.getByLabelText('Biografía'), { target: { value: 'Trail' } })
    save()
    expect(await screen.findByText('Mi perfil')).toBeTruthy()
  })

  it('an empty «Tu zona» forgets the zone instead of sending an invalid city', async () => {
    renderPage()
    fireEvent.change(screen.getByLabelText('Tu zona'), { target: { value: '  ' } })
    save()
    expect(await screen.findByText('Mi perfil')).toBeTruthy()
    expect(clearHomeZone).toHaveBeenCalled()
    expect(updateUserProfile).not.toHaveBeenCalled()
    expect(locateCity).not.toHaveBeenCalled()
  })
})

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

describe('EditProfile, opened from «Primeros pasos» (T101)', () => {
  beforeEach(() => {
    window.HTMLElement.prototype.scrollIntoView = vi.fn()
  })

  it('?campo=bio focuses the bio and brings it into view', async () => {
    renderPage('/settings/profile?campo=bio')
    const bio = screen.getByLabelText('Biografía')
    await waitFor(() => expect(document.activeElement).toBe(bio))
    expect(bio.scrollIntoView).toHaveBeenCalled()
    expect(bio.getAttribute('placeholder')).toBe('Corro por el monte los domingos')
  })

  it('?campo=foto focuses the photo button without opening the picker', async () => {
    renderPage('/settings/profile?campo=foto')
    await waitFor(() => expect(document.activeElement).toBe(screen.getByRole('button', { name: /foto de perfil/ })))
  })

  it('an unknown or missing campo focuses nothing', async () => {
    renderPage('/settings/profile?campo=nombre')
    await screen.findByLabelText('Biografía')
    expect(document.activeElement).toBe(document.body)
  })
})
