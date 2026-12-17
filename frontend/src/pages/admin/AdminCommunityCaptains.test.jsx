import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import AdminCommunityCaptains from './AdminCommunityCaptains.jsx'
import AdminOwnerRuleWarnings from './AdminOwnerRuleWarnings.jsx'
import * as service from '../../features/admin/services/coordinators.service.js'

vi.mock('../../features/admin/services/coordinators.service.js', () => ({
  getCaptainsRequest: vi.fn(),
  designateCaptainRequest: vi.fn(),
  removeCaptainRequest: vi.fn(),
  transferOwnershipRequest: vi.fn(),
  getRoleLogRequest: vi.fn(),
  getOwnerRuleWarningsRequest: vi.fn(),
}))

const captain = (over = {}) => ({
  username: 'irene',
  fullName: 'Irene Gil',
  profilePictureUrl: null,
  role: 'OWNER',
  designated: false,
  association: false,
  ...over,
})

const community = (over = {}) => ({
  slug: 'trail-vigo',
  name: 'Trail Vigo',
  verified: true,
  ownerRuleMet: false,
  captains: [captain(), captain({ username: 'bea', fullName: 'Bea Sanz', role: 'MODERATOR' })],
  ...over,
})

function renderScreen() {
  return render(
    <MemoryRouter initialEntries={['/admin/communities/trail-vigo/captains']}>
      <Routes>
        <Route path="/admin/communities/:slug/captains" element={<AdminCommunityCaptains />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('AdminCommunityCaptains (T76)', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    service.getRoleLogRequest.mockResolvedValue({ items: [], nextBefore: null })
  })

  it('shows the captains, the warning of the owner rule and the changes of role made by the captains', async () => {
    service.getCaptainsRequest.mockResolvedValue(community())
    service.getRoleLogRequest.mockResolvedValue({
      items: [{ id: 'l1', action: 'PROMOTE', actorUsername: 'irene', targetUsername: 'bea', createdAt: '2026-12-01T10:00:00Z' }],
      nextBefore: null,
    })
    renderScreen()

    expect(await screen.findByText('Irene Gil')).toBeInTheDocument()
    expect(screen.getByText('@irene · Propietaria')).toBeInTheDocument()
    expect(screen.getByText('@bea · Moderadora')).toBeInTheDocument()
    expect(screen.getByRole('note')).toHaveTextContent('La propietaria no es la cuenta de la asociación ni una coordinadora designada.')
    expect(await screen.findByText(/@irene nombró moderadora a @bea/)).toBeInTheDocument()
    expect(service.getCaptainsRequest).toHaveBeenCalledWith('trail-vigo')
  })

  it('designates a member from the field, at once, and reloads', async () => {
    service.getCaptainsRequest.mockResolvedValueOnce(community())
      .mockResolvedValueOnce(community({ ownerRuleMet: true }))
    service.designateCaptainRequest.mockResolvedValue(undefined)
    renderScreen()

    fireEvent.change(await screen.findByLabelText('Designar a una miembro'), { target: { value: '@laura' } })
    fireEvent.click(screen.getByRole('button', { name: 'Designar coordinadora' }))

    await waitFor(() => expect(service.designateCaptainRequest).toHaveBeenCalledWith('trail-vigo', '@laura'))
    await waitFor(() => expect(screen.queryByRole('note')).not.toBeInTheDocument())
    expect(screen.getByLabelText('Designar a una miembro')).toHaveValue('')
  })

  it('says in place why a designation failed', async () => {
    service.getCaptainsRequest.mockResolvedValue(community())
    service.designateCaptainRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 404 }))
    renderScreen()

    fireEvent.change(await screen.findByLabelText('Designar a una miembro'), { target: { value: 'nadie' } })
    fireEvent.click(screen.getByRole('button', { name: 'Designar coordinadora' }))

    expect(await screen.findByText('Esa usuaria no es miembro de la comunidad.')).toBeInTheDocument()
  })

  it('makes a moderator the owner after confirming, telling that the seal stays', async () => {
    service.getCaptainsRequest.mockResolvedValue(community())
    service.transferOwnershipRequest.mockResolvedValue(undefined)
    renderScreen()

    fireEvent.click(await screen.findByRole('button', { name: 'Opciones de @bea' }))
    fireEvent.click(screen.getByRole('menuitem', { name: 'Hacer propietaria' }))
    const sheet = await screen.findByRole('dialog')
    expect(sheet).toHaveTextContent('La propiedad pasa a @bea y @irene sigue como moderadora. La comunidad conserva el sello.')
    fireEvent.click(within(sheet).getByRole('button', { name: 'Hacer propietaria' }))

    await waitFor(() => expect(service.transferOwnershipRequest).toHaveBeenCalledWith('trail-vigo', 'bea'))
    await waitFor(() => expect(service.getCaptainsRequest).toHaveBeenCalledTimes(2))
  })

  it('removes a moderator after confirming; the owner has no such option', async () => {
    service.getCaptainsRequest.mockResolvedValue(community({
      captains: [captain({ designated: true }), captain({ username: 'bea', fullName: 'Bea Sanz', role: 'MODERATOR' })],
    }))
    service.removeCaptainRequest.mockResolvedValue(undefined)
    renderScreen()

    // A designated owner: nothing left to do on her row
    await screen.findByText('@irene · Propietaria · Designada')
    expect(screen.queryByRole('button', { name: 'Opciones de @irene' })).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Opciones de @bea' }))
    fireEvent.click(screen.getByRole('menuitem', { name: 'Retirar de capitana' }))
    const sheet = await screen.findByRole('dialog')
    fireEvent.click(within(sheet).getByRole('button', { name: 'Retirar' }))
    await waitFor(() => expect(service.removeCaptainRequest).toHaveBeenCalledWith('trail-vigo', 'bea'))
  })

  it('keeps the error inside the sheet when the change fails', async () => {
    service.getCaptainsRequest.mockResolvedValue(community())
    service.removeCaptainRequest.mockRejectedValue(Object.assign(new Error('No es capitana de esta comunidad'), { status: 409 }))
    renderScreen()

    fireEvent.click(await screen.findByRole('button', { name: 'Opciones de @bea' }))
    fireEvent.click(screen.getByRole('menuitem', { name: 'Retirar de capitana' }))
    const sheet = await screen.findByRole('dialog')
    fireEvent.click(within(sheet).getByRole('button', { name: 'Retirar' }))
    expect(await within(sheet).findByText('No es capitana de esta comunidad')).toBeInTheDocument()
  })

  it('on a community without the seal shows the captains but offers no change', async () => {
    service.getCaptainsRequest.mockResolvedValue(community({ verified: false }))
    renderScreen()

    expect(await screen.findByText('Las coordinadoras solo se designan en comunidades verificadas.')).toBeInTheDocument()
    expect(screen.queryByLabelText('Designar a una miembro')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Opciones de/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('note')).not.toBeInTheDocument()
  })

  it('tells a missing community apart, with a retry', async () => {
    service.getCaptainsRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 404 }))
    renderScreen()
    expect(await screen.findByText('Esta comunidad no existe.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Reintentar' })).toBeInTheDocument()
  })
})

describe('AdminOwnerRuleWarnings (T76)', () => {
  beforeEach(() => vi.resetAllMocks())

  it('lists the verified communities breaking the owner rule, each one opening its captains', async () => {
    service.getOwnerRuleWarningsRequest.mockResolvedValue({
      items: [
        { id: 'c1', slug: 'trail-vigo', name: 'Trail Vigo', ownerUsername: 'irene', verifiedAt: '2026-11-01T10:00:00Z' },
        { id: 'c2', slug: 'monte-sur', name: 'Monte Sur', ownerUsername: null, verifiedAt: '2026-11-02T10:00:00Z' },
      ],
      nextBefore: null,
    })
    render(<MemoryRouter><AdminOwnerRuleWarnings /></MemoryRouter>)

    const link = await screen.findByRole('link', { name: /Trail Vigo/ })
    expect(link).toHaveAttribute('href', '/admin/communities/trail-vigo/captains')
    expect(link).toHaveTextContent('@irene')
    expect(screen.getByRole('link', { name: /Monte Sur/ })).toHaveTextContent('Sin propietaria')
  })

  it('says so when every verified one meets the rule', async () => {
    service.getOwnerRuleWarningsRequest.mockResolvedValue({ items: [], nextBefore: null })
    render(<MemoryRouter><AdminOwnerRuleWarnings /></MemoryRouter>)
    expect(await screen.findByText(/Todas las verificadas tienen una propietaria designada/)).toBeInTheDocument()
  })
})
