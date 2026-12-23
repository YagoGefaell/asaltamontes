import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import LanguageSettings from './LanguageSettings.jsx'
import SettingsMenu from './SettingsMenu.jsx'
import i18n, { LANGUAGE_KEY } from '../../i18n/index.js'

const updateUserProfile = vi.fn()
const navigate = vi.fn()

vi.mock('../../features/users/hooks/useUserProfile', () => ({
  useUserProfile: () => ({ userProfile: { locale: null }, updateUserProfile }),
}))
vi.mock('../../features/auth/hooks/useAuth', () => ({
  useAuth: () => ({ currentUser: { isVerified: true }, logout: vi.fn() }),
}))
vi.mock('../../features/admin/hooks/useIsStaff', () => ({ useIsStaff: () => 'person' }))
vi.mock('../../features/admin/hooks/useIsAdmin', () => ({ useIsAdmin: () => 'no' }))
vi.mock('../../features/pwa/useInstallApp', () => ({ useInstallApp: () => ({ standalone: true }) }))
vi.mock('../../hooks/usePwaUpdate', () => ({ usePwaUpdate: () => ({ needRefresh: false }) }))
vi.mock('react-router-dom', async (importOriginal) => ({
  ...(await importOriginal()),
  useNavigate: () => navigate,
}))

const renderIn = (ui) => render(<MemoryRouter>{ui}</MemoryRouter>)

describe('LanguageSettings', () => {
  beforeEach(() => {
    updateUserProfile.mockReset()
    navigate.mockReset()
  })

  it('names each language in its own language and marks the current one', () => {
    renderIn(<LanguageSettings />)
    expect(screen.getByRole('radio', { name: 'Español' })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByRole('radio', { name: 'English' })).toHaveAttribute('aria-checked', 'false')
  })

  it('choosing English changes the interface at once, saves it in her account and goes back to Ajustes', async () => {
    updateUserProfile.mockResolvedValue({ locale: 'en' })
    renderIn(<LanguageSettings />)

    fireEvent.click(screen.getByRole('radio', { name: 'English' }))

    expect(i18n.language).toBe('en')
    expect(document.documentElement.lang).toBe('en')
    expect(window.localStorage.getItem(LANGUAGE_KEY)).toBe('en')
    await waitFor(() => expect(updateUserProfile).toHaveBeenCalledWith({ locale: 'en' }))
    await waitFor(() => expect(navigate).toHaveBeenCalledWith('/settings'))
  })

  it('says so in the new language when the account does not take it', async () => {
    updateUserProfile.mockRejectedValue(new Error('down'))
    renderIn(<LanguageSettings />)
    fireEvent.click(screen.getByRole('radio', { name: 'English' }))
    expect(await screen.findByText("Couldn't save the language")).toBeTruthy()
    expect(navigate).not.toHaveBeenCalled()
  })

  it('the current one goes back without saving', () => {
    renderIn(<LanguageSettings />)
    fireEvent.click(screen.getByRole('radio', { name: 'Español' }))
    expect(updateUserProfile).not.toHaveBeenCalled()
    expect(navigate).toHaveBeenCalledWith('/settings')
  })
})

describe('SettingsMenu language row', () => {
  it('shows the language row with the current language, and the menu follows a change', async () => {
    renderIn(<SettingsMenu />)
    expect(screen.getByRole('link', { name: /Idioma/ })).toHaveAttribute('href', '/settings/language')
    expect(screen.getByText('Español')).toBeTruthy()

    await i18n.changeLanguage('en')

    expect(await screen.findByRole('link', { name: /Language/ })).toHaveAttribute('href', '/settings/language')
    expect(screen.getByText('English')).toBeTruthy()
    expect(screen.getByText('Account')).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Log out' })).toBeTruthy()
  })
})
