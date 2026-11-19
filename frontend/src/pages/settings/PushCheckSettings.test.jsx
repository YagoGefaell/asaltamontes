import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import PushCheckSettings from './PushCheckSettings.jsx'
import { getPushDevicesRequest, testPushDeviceRequest } from '../../features/push/push.service'
import { diagnosePush, pushProblem } from '../../features/push/pushDiagnosis'
import { usePushPermission } from '../../features/push/usePushPermission'
import { renewPushDevice, thisPushDeviceId } from '../../features/push/webPush'

vi.mock('../../features/push/push.service', () => ({ getPushDevicesRequest: vi.fn(), testPushDeviceRequest: vi.fn() }))
vi.mock('../../features/push/pushDiagnosis', async (importOriginal) => ({
  ...(await importOriginal()),
  diagnosePush: vi.fn(),
}))
vi.mock('../../features/push/usePushPermission', () => ({ usePushPermission: vi.fn() }))
vi.mock('../../features/push/webPush', () => ({ renewPushDevice: vi.fn(), thisPushDeviceId: vi.fn() }))

const OK = { ios: false, installed: false, supported: true, permission: 'granted', subscribed: true, worker: 'ok', server: 'on' }
const DEVICES = [
  { publicId: 'd-1', label: 'Safari en iPhone', lastUsedAt: '2026-11-17T10:00:00Z' },
  { publicId: 'd-2', label: 'Chrome en Mac', lastUsedAt: '2026-11-10T10:00:00Z' },
]

const renderPage = () => render(<MemoryRouter><PushCheckSettings /></MemoryRouter>)

function pushState(overrides = {}) {
  const state = { status: 'on', busy: false, error: '', enable: vi.fn(), disable: vi.fn(), recheck: vi.fn(), ...overrides }
  usePushPermission.mockReturnValue(state)
  return state
}

describe('PushCheckSettings', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    diagnosePush.mockResolvedValue(OK)
    getPushDevicesRequest.mockResolvedValue(DEVICES)
    thisPushDeviceId.mockReturnValue('d-1')
    pushState()
  })

  it('shows each link of the chain and that everything is fine', async () => {
    renderPage()

    expect(await screen.findByText(/Todo está en orden/)).toBeInTheDocument()
    expect(screen.getByText('Permiso').closest('.settings-row')).toHaveTextContent('Concedido')
    expect(screen.getByText('Registrado en el servidor').closest('.settings-row')).toHaveTextContent('Sí')
    expect(screen.getByText('Avisos de la app').closest('.settings-row')).toHaveTextContent('Al día')
    expect(screen.queryByText('App en la pantalla de inicio')).not.toBeInTheDocument()
  })

  it('on an iPhone outside the home screen, says to install the app', async () => {
    diagnosePush.mockResolvedValue({ ...OK, ios: true, installed: false, supported: false, permission: 'unsupported', subscribed: false })
    renderPage()

    expect(await screen.findByText(/Instala la app en la pantalla de inicio/)).toBeInTheDocument()
    expect(screen.getByText('App en la pantalla de inicio').closest('.settings-row')).toHaveTextContent('No')
  })

  it('sends a test notice to this device and shows the real outcome', async () => {
    testPushDeviceRequest.mockResolvedValue({ result: 'DELIVERED', status: 201, reason: null, message: 'El servicio de avisos ha aceptado el aviso.' })
    renderPage()

    fireEvent.click(await screen.findByRole('button', { name: 'Enviar aviso de prueba' }))

    expect(await screen.findByText('El servicio de avisos ha aceptado el aviso.')).toBeInTheDocument()
    expect(testPushDeviceRequest).toHaveBeenCalledWith('d-1')
  })

  it('a rejected notice is shown as an error, and a gone device is looked at again', async () => {
    testPushDeviceRequest.mockResolvedValue({ result: 'GONE', status: 410, reason: null, message: 'Este dispositivo ya no existe.' })
    const state = pushState()
    renderPage()

    fireEvent.click(await screen.findByRole('button', { name: 'Enviar aviso de prueba' }))

    expect(await screen.findByText('Este dispositivo ya no existe.')).toBeInTheDocument()
    await waitFor(() => expect(state.recheck).toHaveBeenCalled())
    expect(diagnosePush.mock.calls.length).toBeGreaterThan(1)
  })

  it('tests her other devices from their row', async () => {
    testPushDeviceRequest.mockRejectedValue(new Error('Demasiadas pruebas seguidas. Vuelve a probar en 40 segundos'))
    renderPage()

    fireEvent.click(await screen.findByRole('button', { name: 'Probar aviso de prueba en Chrome en Mac' }))

    expect(await screen.findByText(/Demasiadas pruebas seguidas/)).toBeInTheDocument()
    expect(testPushDeviceRequest).toHaveBeenCalledWith('d-2')
  })

  it('offers to register again a subscribed device the server no longer has', async () => {
    getPushDevicesRequest.mockResolvedValue([DEVICES[1]])
    renewPushDevice.mockResolvedValue(true)
    renderPage()

    expect(await screen.findByText(/ya no tiene registrado este dispositivo/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Enviar aviso de prueba' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Volver a registrar este dispositivo' }))

    await waitFor(() => expect(renewPushDevice).toHaveBeenCalled())
  })

  it('a worker that cannot show pushes is fixed by turning them on again', async () => {
    diagnosePush.mockResolvedValue({ ...OK, worker: 'waiting' })
    const state = pushState()
    renderPage()

    fireEvent.click(await screen.findByRole('button', { name: 'Activar de nuevo' }))

    expect(state.enable).toHaveBeenCalled()
    expect(pushProblem({ ...OK, worker: 'waiting' }, true).code).toBe('worker')
  })
})
