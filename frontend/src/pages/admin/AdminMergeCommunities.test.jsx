import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import AdminMergeCommunities from './AdminMergeCommunities.jsx'
import * as service from '../../features/admin/services/verification.service.js'

vi.mock('../../features/admin/services/verification.service.js', () => ({
  getMergePreviewRequest: vi.fn(),
  mergeCommunitiesRequest: vi.fn(),
}))

const preview = (over = {}) => ({
  keep: { slug: 'vigo-esp', name: 'Vigo y alrededores ESP', memberCount: 48, verified: true },
  from: { slug: 'asaltamontes-vigo', name: 'Asaltamontes Vigo', memberCount: 21, verified: false },
  membersJoining: 15, membersInBoth: 5, membersExcluded: 1, membersBannedOnlyInFrom: 0,
  events: 9, upcomingEvents: 2, posts: 14, joinRequests: 0, memberCountAfter: 63,
  ...over,
})

const fill = (keep, from, name = '') => {
  fireEvent.change(screen.getByLabelText('Se conserva (identificador)'), { target: { value: keep } })
  fireEvent.change(screen.getByLabelText('Se fusiona en ella (identificador)'), { target: { value: from } })
  fireEvent.change(screen.getByLabelText('Nombre nuevo (opcional)'), { target: { value: name } })
}

describe('AdminMergeCommunities (T66)', () => {
  beforeEach(() => vi.resetAllMocks())

  it('shows what moves before merging, and merges only on confirmation', async () => {
    service.getMergePreviewRequest.mockResolvedValue(preview())
    service.mergeCommunitiesRequest.mockResolvedValue(null)
    render(<AdminMergeCommunities />)

    expect(screen.getByRole('button', { name: 'Ver qué se mueve' })).toBeDisabled()
    fill(' vigo-esp ', 'asaltamontes-vigo', 'Asaltamontes Vigo')
    fireEvent.click(screen.getByRole('button', { name: 'Ver qué se mueve' }))

    expect(await screen.findByText('«Asaltamontes Vigo» pasa a «Vigo y alrededores ESP», que se llamará «Asaltamontes Vigo». No se puede deshacer.')).toBeInTheDocument()
    expect(service.getMergePreviewRequest).toHaveBeenCalledWith('vigo-esp', 'asaltamontes-vigo')
    expect(screen.getByText('Expulsadas que no entran')).toBeInTheDocument()
    expect(screen.getByText('9 (2 próximas)')).toBeInTheDocument()
    expect(screen.queryByText('Solicitudes pendientes')).toBeNull()
    expect(screen.queryByText('Expulsadas solo de la absorbida, siguen')).toBeNull()
    expect(service.mergeCommunitiesRequest).not.toHaveBeenCalled()

    fireEvent.click(screen.getByRole('button', { name: 'Fusionar' }))

    await waitFor(() => expect(service.mergeCommunitiesRequest).toHaveBeenCalledWith('vigo-esp', 'asaltamontes-vigo', 'Asaltamontes Vigo'))
    expect(await screen.findByText('Fusionadas en «Asaltamontes Vigo».')).toBeInTheDocument()
  })

  it('without a new name the kept one keeps its own', async () => {
    service.getMergePreviewRequest.mockResolvedValue(preview({ membersExcluded: 0 }))
    render(<AdminMergeCommunities />)

    fill('vigo-esp', 'asaltamontes-vigo')
    fireEvent.click(screen.getByRole('button', { name: 'Ver qué se mueve' }))

    expect(await screen.findByText('«Asaltamontes Vigo» pasa a «Vigo y alrededores ESP». No se puede deshacer.')).toBeInTheDocument()
    expect(screen.queryByText('Expulsadas que no entran')).toBeNull()
  })

  it('says why the preview failed', async () => {
    service.getMergePreviewRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 404 }))
    render(<AdminMergeCommunities />)

    fill('vigo-esp', 'no-existe')
    fireEvent.click(screen.getByRole('button', { name: 'Ver qué se mueve' }))

    expect(await screen.findByText('No existe ninguna comunidad con ese identificador.')).toBeInTheDocument()
  })

  it('a private community is not merged into a public one', async () => {
    service.getMergePreviewRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 409 }))
    render(<AdminMergeCommunities />)

    fill('vigo-esp', 'grupo-privado')
    fireEvent.click(screen.getByRole('button', { name: 'Ver qué se mueve' }))

    expect(await screen.findByText(/es privada y la que se conserva, pública/)).toBeInTheDocument()
  })

  it('keeps the sheet open with the reason when the merge fails', async () => {
    service.getMergePreviewRequest.mockResolvedValue(preview())
    service.mergeCommunitiesRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 409 }))
    render(<AdminMergeCommunities />)

    fill('vigo-esp', 'asaltamontes-vigo', 'Trail Vigo')
    fireEvent.click(screen.getByRole('button', { name: 'Ver qué se mueve' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Fusionar' }))

    expect(await screen.findByText('Ya existe una comunidad con ese nombre.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Fusionar' })).toBeInTheDocument()
  })
})
