import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import CommunityVerification from './CommunityVerification.jsx'
import * as service from '../../../features/communities/services/verification.service.js'

vi.mock('../../../features/communities/services/verification.service.js', () => ({
  getVerificationRequestRequest: vi.fn(),
  requestVerificationRequest: vi.fn(),
}))

const community = (over = {}) => ({ slug: 'trail-vigo', name: 'Trail Vigo', role: 'OWNER', verified: false, ...over })
const future = () => new Date(Date.now() + 10 * 86400000).toISOString()
const past = () => new Date(Date.now() - 86400000).toISOString()

describe('CommunityVerification (T33b)', () => {
  beforeEach(() => vi.resetAllMocks())

  it('validates an empty reason and a non-web link before sending', async () => {
    service.getVerificationRequestRequest.mockResolvedValue(null)
    render(<CommunityVerification community={community()} />)

    fireEvent.click(await screen.findByRole('button', { name: 'Enviar solicitud' }))
    expect(await screen.findByText(/Cuéntanos por qué/)).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText('Motivo'), { target: { value: 'Somos un club' } })
    fireEvent.change(screen.getByLabelText('Enlace (opcional)'), { target: { value: 'ftp://club' } })
    fireEvent.click(screen.getByRole('button', { name: 'Enviar solicitud' }))
    expect(await screen.findByText(/debe empezar por http/)).toBeInTheDocument()
    expect(service.requestVerificationRequest).not.toHaveBeenCalled()
  })

  it('sends the request and then shows it as in review', async () => {
    service.getVerificationRequestRequest.mockResolvedValue(null)
    service.requestVerificationRequest.mockResolvedValue({
      status: 'PENDING', reason: 'Somos un club', link: null, createdAt: '2026-11-02T10:00:00Z',
    })
    render(<CommunityVerification community={community()} />)

    fireEvent.change(await screen.findByLabelText('Motivo'), { target: { value: 'Somos un club' } })
    fireEvent.click(screen.getByRole('button', { name: 'Enviar solicitud' }))

    expect(await screen.findByText('En revisión')).toBeInTheDocument()
    expect(service.requestVerificationRequest).toHaveBeenCalledWith('trail-vigo', { reason: 'Somos un club', link: '' })
    expect(screen.queryByRole('button', { name: 'Enviar solicitud' })).toBeNull()
  })

  it('shows the server error inline (409) and the wait on 429', async () => {
    service.getVerificationRequestRequest.mockResolvedValue(null)
    service.requestVerificationRequest
      .mockRejectedValueOnce(Object.assign(new Error('Ya tienes una solicitud pendiente'), { status: 409 }))
      .mockRejectedValueOnce(Object.assign(new Error('x'), { status: 429, retryAfter: 7200 }))
    render(<CommunityVerification community={community()} />)

    fireEvent.change(await screen.findByLabelText('Motivo'), { target: { value: 'Somos un club' } })
    fireEvent.click(screen.getByRole('button', { name: 'Enviar solicitud' }))
    expect(await screen.findByText('Ya tienes una solicitud pendiente')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Enviar solicitud' }))
    expect(await screen.findByText(/2 horas/)).toBeInTheDocument()
  })

  it('explains a rejection and hides the form during the cooldown', async () => {
    service.getVerificationRequestRequest.mockResolvedValue({
      status: 'REJECTED', resolutionNote: 'No encontramos el club', canRequestAgainAt: future(),
    })
    render(<CommunityVerification community={community()} />)

    expect(await screen.findByText('No encontramos el club')).toBeInTheDocument()
    expect(screen.getByText(/Podrás volver a solicitarla el/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Enviar solicitud' })).toBeNull()
  })

  it('offers the form again once the cooldown has passed', async () => {
    service.getVerificationRequestRequest.mockResolvedValue({
      status: 'REJECTED', resolutionNote: 'Falta información', canRequestAgainAt: past(),
    })
    render(<CommunityVerification community={community()} />)

    expect(await screen.findByRole('button', { name: 'Enviar solicitud' })).toBeInTheDocument()
    expect(screen.getByText('Falta información')).toBeInTheDocument()
  })

  it('says it is verified and warns about losing the seal', async () => {
    service.getVerificationRequestRequest.mockResolvedValue({ status: 'APPROVED' })
    render(<CommunityVerification community={community({ verified: true })} />)

    await waitFor(() => expect(screen.getByText(/Tu comunidad está verificada/)).toBeInTheDocument())
    expect(screen.getByText(/cambias el nombre o transfieres/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Enviar solicitud' })).toBeNull()
  })
})
