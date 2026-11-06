import { act, fireEvent, render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const registerSW = vi.hoisted(() => vi.fn())
vi.mock('virtual:pwa-register', () => ({ registerSW }))

import PwaStatus from './PwaStatus.jsx'
import { PwaUpdateProvider } from '../../features/pwa/PwaUpdateProvider.jsx'

const renderStatus = () => render(<PwaUpdateProvider><PwaStatus /></PwaUpdateProvider>)

let onNeedRefresh
const updateSW = vi.fn()

function setOnline(value) {
  vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(value)
}

beforeEach(() => {
  updateSW.mockReset()
  registerSW.mockImplementation((opts) => {
    onNeedRefresh = opts.onNeedRefresh
    return updateSW
  })
  setOnline(true)
})

describe('PwaStatus', () => {
  it('renders nothing while online and up to date', () => {
    const { container } = renderStatus()
    expect(container).toBeEmptyDOMElement()
    expect(registerSW).toHaveBeenCalledTimes(1)
  })

  it('shows the update notice, and only reloads when the user accepts', () => {
    renderStatus()
    act(() => onNeedRefresh())
    expect(screen.getByText('Versión nueva')).toBeInTheDocument()
    expect(updateSW).not.toHaveBeenCalled()

    fireEvent.click(screen.getByRole('button', { name: 'Actualizar' }))
    expect(updateSW).toHaveBeenCalledWith(true)
    expect(screen.queryByText('Versión nueva')).not.toBeInTheDocument()
  })

  it('"Más tarde" hides the notice without updating', () => {
    renderStatus()
    act(() => onNeedRefresh())
    fireEvent.click(screen.getByRole('button', { name: 'Más tarde' }))
    expect(screen.queryByText('Versión nueva')).not.toBeInTheDocument()
    expect(updateSW).not.toHaveBeenCalled()
  })

  it('shows "Sin conexión" when offline and hides it when the network is back', () => {
    setOnline(false)
    renderStatus()
    expect(screen.getByText(/Sin conexión/)).toBeInTheDocument()

    setOnline(true)
    act(() => {
      window.dispatchEvent(new Event('online'))
    })
    expect(screen.queryByText(/Sin conexión/)).not.toBeInTheDocument()
  })

  it('reacts to going offline', () => {
    renderStatus()
    setOnline(false)
    act(() => {
      window.dispatchEvent(new Event('offline'))
    })
    expect(screen.getByText(/Sin conexión/)).toBeInTheDocument()
  })

  it('checks for a new service worker every hour and when the tab comes back', () => {
    vi.useFakeTimers()
    try {
      let opts
      registerSW.mockImplementation((o) => {
        opts = o
        return updateSW
      })
      renderStatus()
      const registration = { update: vi.fn().mockResolvedValue(undefined) }
      opts.onRegisteredSW('/sw.js', registration)

      vi.advanceTimersByTime(60 * 60 * 1000)
      expect(registration.update).toHaveBeenCalledTimes(1)

      document.dispatchEvent(new Event('visibilitychange'))
      expect(registration.update).toHaveBeenCalledTimes(2)

      setOnline(false)
      vi.advanceTimersByTime(60 * 60 * 1000)
      expect(registration.update).toHaveBeenCalledTimes(2)
    } finally {
      vi.useRealTimers()
    }
  })
})
