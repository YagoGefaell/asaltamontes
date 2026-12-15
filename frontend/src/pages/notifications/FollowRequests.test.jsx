import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import FollowRequests from './FollowRequests.jsx'

const getFollowRequestsRequest = vi.hoisted(() => vi.fn())
const decideFollowRequest = vi.hoisted(() => vi.fn())
vi.mock('../../features/users/services/users.service', () => ({ getFollowRequestsRequest, decideFollowRequest }))
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ incrementFollowers: vi.fn() }) }))

const page = (content, last = true) => ({ content, last, totalElements: content.length })
const renderPage = () => render(<MemoryRouter><FollowRequests /></MemoryRouter>)

beforeEach(() => vi.clearAllMocks())

describe('FollowRequests screen (T40b)', () => {
  it('lists the pending requests from the real state, newest first', async () => {
    getFollowRequestsRequest.mockResolvedValue(page([
      { username: 'ana', fullName: 'Ana Ruiz' }, { username: 'bea', fullName: 'Bea Gil' },
    ]))
    renderPage()

    expect(await screen.findByText('Ana Ruiz quiere seguirte')).toBeTruthy()
    expect(screen.getByText('@bea')).toBeTruthy()
    expect(getFollowRequestsRequest).toHaveBeenCalledWith(0, 20)
  })

  it('accepting or rejecting stays in the row without reloading the list', async () => {
    getFollowRequestsRequest.mockResolvedValue(page([{ username: 'ana', fullName: 'Ana Ruiz' }, { username: 'bea', fullName: 'Bea Gil' }]))
    decideFollowRequest.mockResolvedValue(true)
    renderPage()

    fireEvent.click(await screen.findByRole('button', { name: 'Aceptar la solicitud de ana' }))
    expect(await screen.findByText('Solicitud aceptada')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: 'Rechazar la solicitud de bea' }))
    expect(await screen.findByText('Solicitud rechazada')).toBeTruthy()

    expect(decideFollowRequest).toHaveBeenCalledWith('ana', 'approve')
    expect(decideFollowRequest).toHaveBeenCalledWith('bea', 'reject')
    expect(getFollowRequestsRequest).toHaveBeenCalledTimes(1)
  })

  it('says there is nothing pending', async () => {
    getFollowRequestsRequest.mockResolvedValue(page([]))
    renderPage()
    expect(await screen.findByText('No tienes solicitudes pendientes')).toBeTruthy()
  })

  it('shows the error and retries', async () => {
    getFollowRequestsRequest.mockRejectedValueOnce(new Error('Sin conexión')).mockResolvedValue(page([{ username: 'ana', fullName: 'Ana Ruiz' }]))
    renderPage()

    expect((await screen.findByRole('alert')).textContent).toContain('Sin conexión')
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    await waitFor(() => expect(screen.getByText('Ana Ruiz quiere seguirte')).toBeTruthy())
  })

  it('loads with the shape of the rows, not «Cargando…» (T70c)', async () => {
    getFollowRequestsRequest.mockReturnValue(new Promise(() => {}))
    renderPage()
    expect(screen.getByRole('status', { name: 'Cargando solicitudes' })).toBeTruthy()
    expect(screen.queryByText(/Cargando/)).toBeNull()
  })
})
