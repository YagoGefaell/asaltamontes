import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const registerSW = vi.hoisted(() => vi.fn())
vi.mock('virtual:pwa-register', () => ({ registerSW }))

import AppVersionRow from './AppVersionRow.jsx'
import { PwaUpdateProvider } from './PwaUpdateProvider.jsx'
import PwaStatus from '../../shared/components/PwaStatus.jsx'

let opts
const updateSW = vi.fn()

function renderApp() {
  return render(<PwaUpdateProvider><PwaStatus /><AppVersionRow /></PwaUpdateProvider>)
}

beforeEach(() => {
  updateSW.mockReset()
  registerSW.mockImplementation((o) => {
    opts = o
    return updateSW
  })
  vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(true)
})

describe('AppVersionRow (BUG-106)', () => {
  it('after «Más tarde» Settings still offers «Actualizar ahora», which updates', () => {
    renderApp()
    act(() => opts.onNeedRefresh())
    fireEvent.click(screen.getByRole('button', { name: 'Más tarde' }))
    expect(screen.queryByText('Versión nueva')).not.toBeInTheDocument()

    expect(screen.getByText('Hay una versión nueva')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Actualizar ahora' }))
    expect(updateSW).toHaveBeenCalledWith(true)
  })

  it('without a new version it offers to look for one, and says so when there is none', async () => {
    renderApp()
    const registration = { update: vi.fn().mockResolvedValue(undefined), installing: null, waiting: null }
    act(() => opts.onRegisteredSW('/sw.js', registration))
    expect(screen.queryByRole('button', { name: 'Actualizar ahora' })).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Buscar actualizaciones' }))
    expect(await screen.findByText('Ya tienes la última versión')).toBeInTheDocument()
    expect(registration.update).toHaveBeenCalledTimes(1)
  })

  it('a new version found while checking turns into «Actualizar ahora»', async () => {
    renderApp()
    const registration = { update: vi.fn().mockResolvedValue(undefined), installing: null, waiting: {} }
    act(() => opts.onRegisteredSW('/sw.js', registration))

    fireEvent.click(screen.getByRole('button', { name: 'Buscar actualizaciones' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Actualizar ahora' })).toBeInTheDocument())
  })

  it('shows the build, the state, the last check and how the app is used', async () => {
    renderApp()
    expect(screen.getByText('Compilación')).toBeInTheDocument()
    expect(screen.getByText('Al día')).toBeInTheDocument()
    expect(screen.getByText('En esta sesión, aún no')).toBeInTheDocument()
    expect(screen.getByText('Navegador')).toBeInTheDocument()

    const registration = { update: vi.fn().mockResolvedValue(undefined), installing: null, waiting: null }
    act(() => opts.onRegisteredSW('/sw.js', registration))
    fireEvent.click(screen.getByRole('button', { name: 'Buscar actualizaciones' }))
    expect(await screen.findByText('ahora')).toBeInTheDocument()
  })

  it('offline: does not pretend the app is up to date', () => {
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)
    renderApp()
    fireEvent.click(screen.getByRole('button', { name: 'Buscar actualizaciones' }))
    expect(screen.getAllByText(/Sin conexión/).length).toBeGreaterThan(0)
    expect(screen.queryByText('Ya tienes la última versión')).not.toBeInTheDocument()
  })
})
