import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import NotificationSettings from './NotificationSettings.jsx'
import {
  getNotificationPreferencesRequest,
  updateNotificationPreferencesRequest,
} from '../../features/notifications/services/notifications.service'
import { getPushDevicesRequest } from '../../features/push/push.service'
import { usePushPermission } from '../../features/push/usePushPermission'
import { removePushDevice, renewPushDevice, thisPushDeviceId } from '../../features/push/webPush'

vi.mock('../../features/notifications/services/notifications.service', () => ({
  getNotificationPreferencesRequest: vi.fn(),
  updateNotificationPreferencesRequest: vi.fn(),
}))
vi.mock('../../features/push/push.service', () => ({ getPushDevicesRequest: vi.fn() }))
vi.mock('../../features/push/usePushPermission', () => ({ usePushPermission: vi.fn() }))
vi.mock('../../features/push/webPush', () => ({ removePushDevice: vi.fn(), renewPushDevice: vi.fn(), thisPushDeviceId: vi.fn() }))

const renderPage = () => render(<MemoryRouter><NotificationSettings /></MemoryRouter>)

const DEVICES = [
  { publicId: 'd-1', label: 'Chrome en Android', lastUsedAt: '2026-11-17T10:00:00Z' },
  { publicId: 'd-2', label: 'Safari en iPhone', lastUsedAt: '2026-11-10T10:00:00Z' },
]

function pushState(overrides = {}) {
  const state = { status: 'on', busy: false, error: '', enable: vi.fn(), disable: vi.fn(), recheck: vi.fn(), ...overrides }
  usePushPermission.mockReturnValue(state)
  return state
}

describe('NotificationSettings', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getNotificationPreferencesRequest.mockResolvedValue({
      types: { NEW_FOLLOWER: true, EVENT_JOINED: false },
      chatMessages: true,
      pushPreview: true,
    })
    getPushDevicesRequest.mockResolvedValue(DEVICES)
    thisPushDeviceId.mockReturnValue('d-1')
    pushState()
  })

  it('shows a switch per type with its current value', async () => {
    renderPage()

    const follower = await screen.findByLabelText('Alguien empieza a seguirme')
    expect(follower.checked).toBe(true)
    expect(screen.getByLabelText('Alguien se apunta a una quedada mía').checked).toBe(false)
  })

  it('saves a change and flips at once', async () => {
    updateNotificationPreferencesRequest.mockResolvedValue({})
    renderPage()
    const follower = await screen.findByLabelText('Alguien empieza a seguirme')

    fireEvent.click(follower)

    expect(follower.checked).toBe(false)
    await waitFor(() => expect(updateNotificationPreferencesRequest).toHaveBeenCalledWith({ types: { NEW_FOLLOWER: false } }))
  })

  it('rolls the switch back when saving fails', async () => {
    updateNotificationPreferencesRequest.mockRejectedValue(new Error('No se pudo'))
    renderPage()
    const follower = await screen.findByLabelText('Alguien empieza a seguirme')

    fireEvent.click(follower)

    await waitFor(() => expect(follower.checked).toBe(true))
    expect(await screen.findByText('No se pudo')).toBeTruthy()
  })

  it('groups the switches by what they are about', async () => {
    renderPage()
    await screen.findByLabelText('Alguien empieza a seguirme')

    const titles = screen.getAllByRole('heading', { level: 3 }).map((heading) => heading.textContent)
    expect(titles).toEqual([
      'En este dispositivo', 'Personas', 'Quedadas', 'Chats y grupos', 'Publicaciones', 'Pantalla de bloqueo',
      'Dispositivos con notificaciones',
    ])
    const quedadas = screen.getByRole('heading', { name: 'Quedadas' }).closest('section')
    expect(quedadas.querySelectorAll('input[type="checkbox"]')).toHaveLength(9) // T59d: «Una comunidad mía publica una quedada»; T79a: «¿Fuiste?»; T87: primera vez y anfitriona
  })

  it('has the chat messages switch next to the types, and saves it without touching them', async () => {
    updateNotificationPreferencesRequest.mockResolvedValue({})
    renderPage()
    const chats = (await screen.findByLabelText('Alguien me escribe en un chat'))

    expect(chats.closest('section').querySelector('h3').textContent).toBe('Chats y grupos')
    fireEvent.click(chats)

    expect(chats.checked).toBe(false)
    await waitFor(() => expect(updateNotificationPreferencesRequest).toHaveBeenCalledWith({ chatMessages: false }))
  })

  it('saves the preview switch and rolls it back if saving fails', async () => {
    updateNotificationPreferencesRequest.mockRejectedValue(new Error('Sin red'))
    renderPage()
    const preview = await screen.findByLabelText('Mostrar el principio del mensaje')
    expect(preview.checked).toBe(true)

    fireEvent.click(preview)

    expect(updateNotificationPreferencesRequest).toHaveBeenCalledWith({ pushPreview: false })
    await waitFor(() => expect(preview.checked).toBe(true))
  })

  describe('permission of this device', () => {
    it('on: says so and turns them off from a button', async () => {
      const state = pushState({ status: 'on' })
      renderPage()

      expect(await screen.findByText('Activadas')).toBeTruthy()
      fireEvent.click(screen.getByRole('button', { name: 'Desactivar en este dispositivo' }))
      expect(state.disable).toHaveBeenCalled()
    })

    it('ask: offers to turn them on, only from a tap', async () => {
      const state = pushState({ status: 'ask' })
      renderPage()

      expect(await screen.findByText('Desactivadas')).toBeTruthy()
      expect(state.enable).not.toHaveBeenCalled()
      fireEvent.click(screen.getByRole('button', { name: 'Activar notificaciones' }))
      expect(state.enable).toHaveBeenCalled()
    })

    it('denied: explains it is the browser who blocks them and offers no button', async () => {
      pushState({ status: 'denied' })
      renderPage()

      expect(await screen.findByText('Bloqueadas')).toBeTruthy()
      expect(screen.getByText(/permítelas en los ajustes del navegador/)).toBeTruthy()
      expect(screen.queryByRole('button', { name: /Activar/ })).toBeNull()
    })

    it('iPhone without the app installed: points to the install screen', async () => {
      pushState({ status: 'ios-install' })
      renderPage()

      const link = await screen.findByRole('link', { name: /Cómo instalar la app/ })
      expect(link.getAttribute('href')).toBe('/settings/install')
    })

    it('unsupported: says so, hides the devices when there are none, and the page still works', async () => {
      pushState({ status: 'unsupported' })
      getPushDevicesRequest.mockResolvedValue([])
      renderPage()

      expect(await screen.findByText('No disponibles')).toBeTruthy()
      await waitFor(() => expect(getPushDevicesRequest).toHaveBeenCalled())
      expect(screen.queryByRole('heading', { name: 'Dispositivos con notificaciones' })).toBeNull()
      expect(screen.getByLabelText('Alguien empieza a seguirme')).toBeTruthy()
    })

    it('shows the error of turning them on or off', async () => {
      pushState({ status: 'ask', error: 'No hemos podido activar las notificaciones. Inténtalo de nuevo.' })
      renderPage()

      expect(await screen.findByText(/No hemos podido activar/)).toBeTruthy()
    })
  })

  describe('devices', () => {
    it('lists them and marks this one', async () => {
      renderPage()

      const list = (await screen.findByText('Chrome en Android')).closest('section')
      expect(within(list).getByText(/Este dispositivo/)).toBeTruthy()
      expect(within(list).getByText('Safari en iPhone')).toBeTruthy()
      expect(within(list).getAllByRole('button', { name: /Quitar/ })).toHaveLength(2)
    })

    it('empty list: informs, with no call to action', async () => {
      getPushDevicesRequest.mockResolvedValue([])
      renderPage()

      expect(await screen.findByText('Ningún dispositivo')).toBeTruthy()
      expect(screen.queryByRole('button', { name: /Quitar/ })).toBeNull()
    })

    it('removes one and takes it off the list; removing this one rechecks the permission', async () => {
      const state = pushState({ status: 'on' })
      removePushDevice.mockResolvedValue(undefined)
      renderPage()
      await screen.findByText('Chrome en Android')

      fireEvent.click(screen.getByRole('button', { name: 'Quitar Safari en iPhone' }))
      await waitFor(() => expect(screen.queryByText('Safari en iPhone')).toBeNull())
      expect(removePushDevice).toHaveBeenCalledWith('d-2')
      expect(state.recheck).not.toHaveBeenCalled()

      fireEvent.click(screen.getByRole('button', { name: 'Quitar Chrome en Android' }))
      await waitFor(() => expect(screen.queryByText('Chrome en Android')).toBeNull())
      expect(removePushDevice).toHaveBeenCalledWith('d-1')
      expect(state.recheck).toHaveBeenCalled()
    })

    it('keeps the device and says why when removing fails', async () => {
      removePushDevice.mockRejectedValue(new Error('Sin conexión'))
      renderPage()
      await screen.findByText('Safari en iPhone')

      fireEvent.click(screen.getByRole('button', { name: 'Quitar Safari en iPhone' }))

      expect(await screen.findByText('Sin conexión')).toBeTruthy()
      expect(screen.getByText('Safari en iPhone')).toBeTruthy()
    })
  })

  it('links to the push check (T49c2)', async () => {
    renderPage()

    expect(await screen.findByRole('link', { name: /Comprobar los avisos/ })).toHaveAttribute('href', '/settings/notifications/check')
  })

  it('warns when the server no longer has this device, and registers it again', async () => {
    getPushDevicesRequest.mockResolvedValueOnce([DEVICES[1]]).mockResolvedValue(DEVICES)
    renewPushDevice.mockResolvedValue(true)
    renderPage()

    fireEvent.click(await screen.findByRole('button', { name: 'Volver a registrar este dispositivo' }))

    await waitFor(() => expect(renewPushDevice).toHaveBeenCalled())
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Volver a registrar este dispositivo' })).not.toBeInTheDocument())
  })

  it('does not warn when the device list could not be loaded', async () => {
    getPushDevicesRequest.mockRejectedValue(new Error('offline'))
    renderPage()

    await screen.findByLabelText('Alguien empieza a seguirme')
    expect(screen.queryByRole('button', { name: 'Volver a registrar este dispositivo' })).not.toBeInTheDocument()
  })

  it('loads with the shape of the settings rows, not «Cargando…» (T70c)', () => {
    pushState()
    getNotificationPreferencesRequest.mockReturnValue(new Promise(() => {}))
    renderPage()
    expect(screen.getByRole('status', { name: 'Cargando ajustes' })).toBeTruthy()
    expect(screen.queryByText(/Cargando/)).toBeNull()
  })
})
