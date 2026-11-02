import { act, fireEvent, render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const registerSW = vi.hoisted(() => vi.fn())
vi.mock('virtual:pwa-register', () => ({ registerSW }))

import PwaStatus from './PwaStatus.jsx'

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
    const { container } = render(<PwaStatus />)
    expect(container).toBeEmptyDOMElement()
    expect(registerSW).toHaveBeenCalledTimes(1)
  })

  it('shows the update notice, and only reloads when the user accepts', () => {
    render(<PwaStatus />)
    act(() => onNeedRefresh())
    expect(screen.getByText('Hay una versión nueva')).toBeInTheDocument()
    expect(updateSW).not.toHaveBeenCalled()

    fireEvent.click(screen.getByRole('button', { name: 'Actualizar' }))
    expect(updateSW).toHaveBeenCalledWith(true)
    expect(screen.queryByText('Hay una versión nueva')).not.toBeInTheDocument()
  })

  it('"Más tarde" hides the notice without updating', () => {
    render(<PwaStatus />)
    act(() => onNeedRefresh())
    fireEvent.click(screen.getByRole('button', { name: 'Más tarde' }))
    expect(screen.queryByText('Hay una versión nueva')).not.toBeInTheDocument()
    expect(updateSW).not.toHaveBeenCalled()
  })

  it('shows "Sin conexión" when offline and hides it when the network is back', () => {
    setOnline(false)
    render(<PwaStatus />)
    expect(screen.getByText(/Sin conexión/)).toBeInTheDocument()

    setOnline(true)
    act(() => {
      window.dispatchEvent(new Event('online'))
    })
    expect(screen.queryByText(/Sin conexión/)).not.toBeInTheDocument()
  })

  it('reacts to going offline', () => {
    render(<PwaStatus />)
    setOnline(false)
    act(() => {
      window.dispatchEvent(new Event('offline'))
    })
    expect(screen.getByText(/Sin conexión/)).toBeInTheDocument()
  })
})
