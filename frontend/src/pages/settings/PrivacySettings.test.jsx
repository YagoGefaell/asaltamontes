import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import PrivacySettings from './PrivacySettings.jsx'
import DmPolicySettings from './DmPolicySettings.jsx'
import BlockedUsers from './BlockedUsers.jsx'
import EventVisibilitySettings from './EventVisibilitySettings.jsx'
import { getBlockedUsersRequest, unblockUserRequest } from '../../features/users/services/users.service'

const updateUserProfile = vi.fn()
const navigate = vi.fn()
const profile = vi.hoisted(() => ({ value: { dmPolicy: 'EVERYONE', isPublicProfile: true } }))

vi.mock('../../features/users/hooks/useUserProfile', () => ({
  useUserProfile: () => ({ userProfile: profile.value, updateUserProfile }),
}))
vi.mock('../../features/users/services/users.service', () => ({
  getBlockedUsersRequest: vi.fn(),
  unblockUserRequest: vi.fn(),
}))
vi.mock('react-router-dom', async (importOriginal) => ({
  ...(await importOriginal()),
  useNavigate: () => navigate,
}))

const renderIn = (ui) => render(<MemoryRouter>{ui}</MemoryRouter>)

describe('PrivacySettings', () => {
  beforeEach(() => {
    updateUserProfile.mockReset()
    navigate.mockReset()
    getBlockedUsersRequest.mockReset().mockResolvedValue({ content: [{}], last: true, totalElements: 3 })
    profile.value = { dmPolicy: 'EVERYONE', isPublicProfile: true }
  })

  it('has the private-profile switch here, inverse of the public flag', async () => {
    updateUserProfile.mockResolvedValue({})
    renderIn(<PrivacySettings />)
    const toggle = screen.getByLabelText('Perfil privado')
    expect(toggle.checked).toBe(false)

    fireEvent.click(toggle)

    await waitFor(() => expect(updateUserProfile).toHaveBeenCalledWith({ isPublicProfile: false }))
  })

  it('shows the current message policy and the blocked count as rows that open their screens', async () => {
    profile.value = { dmPolicy: 'MUTUALS', isPublicProfile: false }
    renderIn(<PrivacySettings />)

    const messages = screen.getByRole('link', { name: /Quién puede escribirme/ })
    expect(messages).toHaveAttribute('href', '/settings/privacy/messages')
    expect(messages).toHaveTextContent('Mutuas')
    expect(screen.getByLabelText('Perfil privado').checked).toBe(true)
    const blocked = await screen.findByRole('link', { name: /Usuarias bloqueadas\s*3/ })
    expect(blocked).toHaveAttribute('href', '/settings/privacy/blocked')
    expect(document.querySelector('select')).toBeNull()
  })

  it('shows an error when the private-profile change is refused', async () => {
    updateUserProfile.mockResolvedValue(null)
    renderIn(<PrivacySettings />)
    fireEvent.click(screen.getByLabelText('Perfil privado'))
    expect(await screen.findByText('No se ha podido guardar el cambio')).toBeTruthy()
  })
})

describe('DmPolicySettings', () => {
  beforeEach(() => {
    updateUserProfile.mockReset()
    navigate.mockReset()
    profile.value = { dmPolicy: 'EVERYONE', isPublicProfile: true }
  })

  it('marks the current option, saves the chosen one and goes back to Privacidad', async () => {
    updateUserProfile.mockResolvedValue({ dmPolicy: 'NOBODY' })
    renderIn(<DmPolicySettings />)
    expect(screen.getByRole('radio', { name: 'Cualquier usuaria (las desconocidas, como solicitud)' })).toHaveAttribute('aria-checked', 'true')

    fireEvent.click(screen.getByRole('radio', { name: 'Nadie' }))

    await waitFor(() => expect(updateUserProfile).toHaveBeenCalledWith({ dmPolicy: 'NOBODY' }))
    await waitFor(() => expect(navigate).toHaveBeenCalledWith('/settings/privacy'))
  })

  it('stays and says so when saving fails', async () => {
    updateUserProfile.mockResolvedValue(null)
    renderIn(<DmPolicySettings />)
    fireEvent.click(screen.getByRole('radio', { name: 'Nadie' }))
    expect(await screen.findByText('No se ha podido guardar la preferencia')).toBeTruthy()
    expect(navigate).not.toHaveBeenCalled()
  })
})

describe('BlockedUsers', () => {
  beforeEach(() => {
    getBlockedUsersRequest.mockReset()
    unblockUserRequest.mockReset()
  })

  it('loads with the shape of the rows, not an empty page (T70c)', () => {
    getBlockedUsersRequest.mockReturnValue(new Promise(() => {}))
    renderIn(<BlockedUsers />)
    expect(screen.getByRole('status', { name: 'Cargando usuarias bloqueadas' })).toBeTruthy()
    expect(screen.queryByText('No has bloqueado a nadie.')).toBeNull()
  })

  it('says when nobody is blocked', async () => {
    getBlockedUsersRequest.mockResolvedValue({ content: [], last: true })
    renderIn(<BlockedUsers />)
    expect(await screen.findByText('No has bloqueado a nadie.')).toBeTruthy()
  })

  it('lists the blocked users and unblocks one at once', async () => {
    getBlockedUsersRequest.mockResolvedValue({
      content: [{ username: 'marta', fullName: 'Marta', profilePictureUrl: null }],
      last: true,
    })
    unblockUserRequest.mockResolvedValue()
    renderIn(<BlockedUsers />)

    expect(await screen.findByText('@marta')).toBeTruthy()
    fireEvent.click(screen.getByText('Desbloquear'))

    await waitFor(() => expect(unblockUserRequest).toHaveBeenCalledWith('marta'))
    await waitFor(() => expect(screen.queryByText('@marta')).toBeNull())
  })

  it('has who sees her events as a row, and choosing saves it and goes back (T94, D-075)', async () => {
    profile.value = { dmPolicy: 'EVERYONE', isPublicProfile: true, eventVisibility: 'FRIENDS' }
    getBlockedUsersRequest.mockResolvedValue({ content: [], last: true, totalElements: 0 })
    renderIn(<PrivacySettings />)
    expect(screen.getByRole('link', { name: /Quién ve mis quedadas/ })).toHaveTextContent('Amigas')

    updateUserProfile.mockResolvedValue({})
    renderIn(<EventVisibilitySettings />)
    expect(screen.getByText('Mis seguidoras')).toBeInTheDocument()
    fireEvent.click(screen.getByText('Todas las usuarias'))
    await waitFor(() => expect(updateUserProfile).toHaveBeenCalledWith({ eventVisibility: 'PUBLIC' }))
    expect(navigate).toHaveBeenCalledWith('/settings/privacy')
  })
})
