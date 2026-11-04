import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import SettingsPage from '../../shared/layouts/SettingsPage.jsx'
import FeedbackSettings from './FeedbackSettings.jsx'
import InstallSettings from './InstallSettings.jsx'
import { resetInstallPromptForTests } from '../../features/pwa/installPrompt'

vi.mock('../../features/feedback/services/feedback.service', async (importOriginal) => ({
  ...(await importOriginal()),
  sendFeedbackRequest: vi.fn().mockResolvedValue({}),
}))

function setStandalone(value) {
  window.matchMedia = vi.fn().mockImplementation((query) => ({
    matches: value && query === '(display-mode: standalone)',
    media: query,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
  }))
}

// Same wiring as app/router.jsx
function renderAt(path) {
  return render(
    <MemoryRouter initialEntries={['/settings', path]} initialIndex={1}>
      <Routes>
        <Route path="/settings" element={<p>menu de ajustes</p>} />
        <Route path="/settings/feedback" element={<SettingsPage title="Enviar feedback" backTo="/settings"><FeedbackSettings /></SettingsPage>} />
        <Route path="/settings/install" element={<SettingsPage title="Instalar app" backTo="/settings"><InstallSettings /></SettingsPage>} />
      </Routes>
    </MemoryRouter>,
  )
}

afterEach(() => {
  delete window.matchMedia
  resetInstallPromptForTests()
})

describe('/settings/feedback', () => {
  it('has its own header with a back arrow to Ajustes and the form (no dialog)', () => {
    setStandalone(false)
    renderAt('/settings/feedback')
    expect(screen.getByRole('heading', { name: 'Enviar feedback' })).toBeInTheDocument()
    expect(screen.getByLabelText('Cuéntanos')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    expect(screen.getByText('menu de ajustes')).toBeInTheDocument()
  })

  it('goes back to Ajustes after sending', async () => {
    setStandalone(false)
    renderAt('/settings/feedback')
    fireEvent.change(screen.getByLabelText('¿Sobre qué quieres escribirnos?'), { target: { value: 'IDEA' } })
    fireEvent.change(screen.getByLabelText('Cuéntanos'), { target: { value: 'Hola' } })
    fireEvent.click(screen.getByRole('button', { name: 'Enviar' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Cerrar' }))
    expect(screen.getByText('menu de ajustes')).toBeInTheDocument()
  })
})

describe('/settings/install', () => {
  it('has its own header and the install help', () => {
    setStandalone(false)
    renderAt('/settings/install')
    expect(screen.getByRole('heading', { name: 'Instalar app' })).toBeInTheDocument()
    expect(screen.getByText(/pantalla de inicio/)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
    expect(screen.getByText('menu de ajustes')).toBeInTheDocument()
  })

  it('opened directly in the installed app, it only says so', () => {
    setStandalone(true)
    renderAt('/settings/install')
    expect(screen.getByText('Ya estás usando la app instalada.')).toBeInTheDocument()
  })
})
