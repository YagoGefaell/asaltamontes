import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import PushPermissionCard, { PUSH_CARD_DISMISSED_KEY } from './PushPermissionCard'
import * as service from './push.service.js'
import * as webPush from './webPush.js'

vi.mock('../auth/hooks/useAuth', () => ({ useAuth: () => ({ isAuthenticated: true }) }))
vi.mock('./push.service.js', () => ({
  getWebPushConfigRequest: vi.fn(),
  registerPushDeviceRequest: vi.fn(),
  unregisterPushDeviceRequest: vi.fn(),
}))
vi.mock('./webPush.js', async (importOriginal) => ({
  ...(await importOriginal()),
  getPushSupport: vi.fn(),
  currentSubscription: vi.fn(),
  enablePush: vi.fn(),
}))

function renderCard() {
  return render(
    <MemoryRouter initialEntries={['/home']}>
      <Routes>
        <Route path="/home" element={<PushPermissionCard />} />
        <Route path="/settings/install" element={<p>Pantalla de instalar</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  localStorage.clear()
  service.getWebPushConfigRequest.mockResolvedValue({ enabled: true, publicKey: 'KEY' })
  webPush.currentSubscription.mockResolvedValue(null)
})

afterEach(() => localStorage.clear())

describe('PushPermissionCard', () => {
  it('offers the notifications and asks the permission only when she taps «Activar»', async () => {
    webPush.getPushSupport.mockReturnValue('default')
    webPush.enablePush.mockResolvedValue('on')
    renderCard()

    const button = await screen.findByRole('button', { name: 'Activar' })
    expect(webPush.enablePush).not.toHaveBeenCalled()

    fireEvent.click(button)

    await waitFor(() => expect(webPush.enablePush).toHaveBeenCalledWith('KEY'))
    // Granted: the card goes away by itself, with no message
    await waitFor(() => expect(screen.queryByRole('region', { name: 'Notificaciones' })).not.toBeInTheDocument())
  })

  it('offers to subscribe when the permission was already granted but this device has no subscription', async () => {
    webPush.getPushSupport.mockReturnValue('granted')
    renderCard()

    expect(await screen.findByRole('button', { name: 'Activar' })).toBeInTheDocument()
  })

  it('is not shown when the notifications are already on', async () => {
    webPush.getPushSupport.mockReturnValue('granted')
    webPush.currentSubscription.mockResolvedValue({ endpoint: 'https://fcm.googleapis.com/fcm/send/x' })
    renderCard()

    await waitFor(() => expect(service.getWebPushConfigRequest).toHaveBeenCalled())
    expect(screen.queryByRole('region', { name: 'Notificaciones' })).not.toBeInTheDocument()
  })

  it('disappears when the browser denies the permission', async () => {
    webPush.getPushSupport.mockReturnValue('default')
    webPush.enablePush.mockResolvedValue('denied')
    renderCard()

    fireEvent.click(await screen.findByRole('button', { name: 'Activar' }))

    await waitFor(() => expect(screen.queryByRole('region', { name: 'Notificaciones' })).not.toBeInTheDocument())
  })

  it('shows a message in place when activating fails, and lets her retry', async () => {
    webPush.getPushSupport.mockReturnValue('default')
    webPush.enablePush.mockRejectedValue(new Error('boom'))
    renderCard()

    fireEvent.click(await screen.findByRole('button', { name: 'Activar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('No hemos podido activar las notificaciones')
    expect(screen.getByRole('button', { name: 'Activar' })).toBeEnabled()
  })

  it.each(['unsupported', 'denied'])('is not shown when the support is %s', async (support) => {
    webPush.getPushSupport.mockReturnValue(support)
    renderCard()

    await waitFor(() => expect(webPush.getPushSupport).toHaveBeenCalled())
    expect(screen.queryByRole('region', { name: 'Notificaciones' })).not.toBeInTheDocument()
  })

  it('is not shown when the server has no push keys', async () => {
    webPush.getPushSupport.mockReturnValue('default')
    service.getWebPushConfigRequest.mockResolvedValue({ enabled: false, publicKey: null })
    renderCard()

    await waitFor(() => expect(service.getWebPushConfigRequest).toHaveBeenCalled())
    expect(screen.queryByRole('region', { name: 'Notificaciones' })).not.toBeInTheDocument()
  })

  it('on an iPhone without the installed app it teaches to install it instead of asking the permission', async () => {
    webPush.getPushSupport.mockReturnValue('ios-install')
    renderCard()

    expect(await screen.findByText('Instala la app para recibir notificaciones')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Activar' })).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Cómo instalarla' }))

    expect(await screen.findByText('Pantalla de instalar')).toBeInTheDocument()
    expect(webPush.enablePush).not.toHaveBeenCalled()
  })

  it('«Ahora no» hides it and remembers it on this device', async () => {
    webPush.getPushSupport.mockReturnValue('default')
    const { unmount } = renderCard()

    fireEvent.click(await screen.findByRole('button', { name: 'Ahora no' }))

    expect(screen.queryByRole('region', { name: 'Notificaciones' })).not.toBeInTheDocument()
    expect(JSON.parse(localStorage.getItem(PUSH_CARD_DISMISSED_KEY))).toBe(true)
    unmount()
    renderCard()
    await waitFor(() => expect(webPush.getPushSupport).toHaveBeenCalled())
    expect(screen.queryByRole('region', { name: 'Notificaciones' })).not.toBeInTheDocument()
  })
})
