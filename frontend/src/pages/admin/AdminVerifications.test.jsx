import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import AdminVerifications from './AdminVerifications.jsx'
import * as service from '../../features/admin/services/verification.service.js'
import * as coordinators from '../../features/admin/services/coordinators.service.js'

vi.mock('../../features/admin/services/verification.service.js', () => ({
  getVerificationRequestsRequest: vi.fn(),
  approveVerificationRequest: vi.fn(),
  rejectVerificationRequest: vi.fn(),
  unverifyCommunityRequest: vi.fn(),
  renameCommunityRequest: vi.fn(),
  getMergePreviewRequest: vi.fn(),
  mergeCommunitiesRequest: vi.fn(),
}))

// T76: the card of the owner rule has its own service
vi.mock('../../features/admin/services/coordinators.service.js', () => ({
  getOwnerRuleWarningsRequest: vi.fn(),
}))

const renderScreen = () => render(<MemoryRouter><AdminVerifications /></MemoryRouter>)

const request = (over = {}) => ({
  id: 'r1',
  community: { slug: 'trail-vigo', name: 'Trail Vigo', city: 'Vigo', memberCount: 12 },
  requesterUsername: 'ana',
  reason: 'Somos el club oficial',
  link: 'https://trailvigo.example',
  createdAt: '2026-11-01T10:00:00Z',
  ...over,
})
const page = (items, nextBefore = null) => ({ items, hasMore: Boolean(nextBefore), nextBefore })

describe('AdminVerifications (T33b)', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    coordinators.getOwnerRuleWarningsRequest.mockResolvedValue({ items: [], nextBefore: null })
  })

  it('lists the pending requests as plain text, with the link opening safely', async () => {
    service.getVerificationRequestsRequest.mockResolvedValue(page([request()]))
    renderScreen()

    expect(await screen.findByText('Trail Vigo')).toBeInTheDocument()
    expect(screen.getByText('Somos el club oficial')).toBeInTheDocument()
    expect(screen.getByText(/Solicitada por @ana/)).toBeInTheDocument()
    const link = screen.getByRole('link', { name: 'https://trailvigo.example' })
    expect(link).toHaveAttribute('rel', 'noopener noreferrer')
  })

  it('does not make a link of anything that is not http(s)', async () => {
    service.getVerificationRequestsRequest.mockResolvedValue(page([request({ link: 'javascript:alert(1)' })]))
    renderScreen()

    expect(await screen.findByText('javascript:alert(1)')).toBeInTheDocument()
    expect(screen.queryByRole('link')).toBeNull()
  })

  it('shows an empty state', async () => {
    service.getVerificationRequestsRequest.mockResolvedValue(page([]))
    renderScreen()
    expect(await screen.findByText('No hay solicitudes pendientes')).toBeInTheDocument()
  })

  it('approves and drops the row', async () => {
    service.getVerificationRequestsRequest.mockResolvedValue(page([request()]))
    service.approveVerificationRequest.mockResolvedValue(null)
    renderScreen()

    fireEvent.click(await screen.findByRole('button', { name: 'Aprobar' }))

    await waitFor(() => expect(screen.queryByText('Trail Vigo')).toBeNull())
    expect(service.approveVerificationRequest).toHaveBeenCalledWith('r1')
  })

  it('shows an inline error when approving fails and keeps the row', async () => {
    service.getVerificationRequestsRequest.mockResolvedValue(page([request()]))
    service.approveVerificationRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 409 }))
    renderScreen()

    fireEvent.click(await screen.findByRole('button', { name: 'Aprobar' }))

    expect(await screen.findByText(/ya estaba resuelta/)).toBeInTheDocument()
    expect(screen.getByText('Trail Vigo')).toBeInTheDocument()
  })

  it('requires a note to reject, then sends it', async () => {
    service.getVerificationRequestsRequest.mockResolvedValue(page([request()]))
    service.rejectVerificationRequest.mockResolvedValue(null)
    renderScreen()

    fireEvent.click(await screen.findByRole('button', { name: 'Rechazar' }))
    const sheet = await screen.findByRole('dialog')
    fireEvent.click(within(sheet).getByRole('button', { name: 'Rechazar' }))
    expect(await within(sheet).findByText(/Escribe el motivo/)).toBeInTheDocument()
    expect(service.rejectVerificationRequest).not.toHaveBeenCalled()

    fireEvent.change(within(sheet).getByLabelText('Motivo'), { target: { value: 'No encontramos el club' } })
    fireEvent.click(within(sheet).getByRole('button', { name: 'Rechazar' }))

    await waitFor(() => expect(service.rejectVerificationRequest).toHaveBeenCalledWith('r1', 'No encontramos el club'))
    await waitFor(() => expect(screen.queryByText('Somos el club oficial')).toBeNull())
  })

  it('removes a seal by hand after confirming', async () => {
    service.getVerificationRequestsRequest.mockResolvedValue(page([]))
    service.unverifyCommunityRequest.mockResolvedValue(null)
    renderScreen()

    fireEvent.change(await screen.findByLabelText('Identificador de la comunidad'), { target: { value: 'trail-vigo' } })
    fireEvent.click(screen.getByRole('button', { name: 'Retirar sello' }))
    const sheet = await screen.findByRole('dialog')
    fireEvent.click(within(sheet).getByRole('button', { name: 'Retirar' }))

    await waitFor(() => expect(service.unverifyCommunityRequest).toHaveBeenCalledWith('trail-vigo'))
    expect(await screen.findByText(/Se ha retirado el sello/)).toBeInTheDocument()
  })

  it('renames a community keeping its seal (T75)', async () => {
    service.getVerificationRequestsRequest.mockResolvedValue(page([]))
    service.renameCommunityRequest.mockResolvedValue(null)
    renderScreen()

    fireEvent.change(await screen.findByLabelText('Comunidad a renombrar (identificador)'), { target: { value: 'trail-vigo' } })
    fireEvent.change(screen.getByLabelText('Nombre nuevo'), { target: { value: 'Asaltamontes Vigo' } })
    fireEvent.click(screen.getByRole('button', { name: 'Renombrar' }))

    await waitFor(() => expect(service.renameCommunityRequest).toHaveBeenCalledWith('trail-vigo', 'Asaltamontes Vigo'))
    expect(await screen.findByText('Ahora se llama «Asaltamontes Vigo».')).toBeInTheDocument()
  })
})
