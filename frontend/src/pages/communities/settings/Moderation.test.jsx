import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import MemberAdminList from './MemberAdminList'
import { BannedList, JoinRequestList } from './PersonRequestList'
import CommunityRequestButton from '../../../shared/components/CommunityRequestButton'
import * as service from '../../../features/communities/services/communities.service'

vi.mock('../../../features/communities/services/communities.service', () => ({
  COMMUNITIES_PAGE_SIZE: 20,
  getCommunityMembersPageRequest: vi.fn(),
  setMemberRoleRequest: vi.fn(),
  muteMemberRequest: vi.fn(),
  unmuteMemberRequest: vi.fn(),
  banMemberRequest: vi.fn(),
  unbanMemberRequest: vi.fn(),
  transferOwnershipRequest: vi.fn(),
  getBannedRequest: vi.fn(),
  getJoinRequestsRequest: vi.fn(),
  approveJoinRequest: vi.fn(),
  rejectJoinRequest: vi.fn(),
  joinCommunityRequest: vi.fn(),
}))

const wrap = (ui) => render(ui)
const members = [
  { username: 'ana', fullName: 'Ana', role: 'MODERATOR', status: 'ACTIVE' },
  { username: 'eva', fullName: 'Eva', role: 'MEMBER', status: 'MUTED' },
]

describe('MemberAdminList', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    service.getCommunityMembersPageRequest.mockResolvedValue({ items: members, hasMore: false })
  })

  const openSheet = (name) => {
    fireEvent.click(screen.getByRole('button', { name: `Opciones de ${name}` }))
    return screen.getByRole('dialog')
  }
  const sheetButtons = (dialog) => Array.from(dialog.querySelectorAll('button')).map((b) => b.textContent)

  it('rows have no action buttons and the owner sees the actions in the sheet', async () => {
    wrap(<MemberAdminList community={{ id: 'c1', role: 'OWNER' }} />)
    expect(await screen.findByText('Silenciada')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Expulsar' })).toBeNull()
    expect(sheetButtons(openSheet('Ana'))).toEqual(
      expect.arrayContaining(['Quitar moderación', 'Silenciar', 'Transferir propiedad', 'Expulsar']),
    )
  })

  it('moderator cannot act on another moderator', async () => {
    wrap(<MemberAdminList community={{ id: 'c1', role: 'MODERATOR' }} />)
    await screen.findByText('Eva')
    expect(screen.queryByRole('button', { name: 'Opciones de Ana' })).toBeNull()
    const buttons = sheetButtons(openSheet('Eva'))
    expect(buttons).toEqual(expect.arrayContaining(['Quitar silencio', 'Expulsar']))
    expect(buttons).not.toContain('Hacer moderadora')
    expect(buttons).not.toContain('Transferir propiedad')
  })

  it('expels with a reason and removes her from the list', async () => {
    service.banMemberRequest.mockResolvedValue(null)
    wrap(<MemberAdminList community={{ id: 'c1', role: 'OWNER' }} />)
    await screen.findByText('Eva')
    fireEvent.click(within_dialog_in(openSheet('Eva'), 'Expulsar'))
    fireEvent.change(screen.getByLabelText('Motivo (opcional)'), { target: { value: 'spam' } })
    fireEvent.click(within_dialog('Expulsar'))
    await waitFor(() => expect(service.banMemberRequest).toHaveBeenCalledWith('c1', 'eva', 'spam'))
    await waitFor(() => expect(screen.queryByText('Eva')).toBeNull())
  })

  it('after expelling, "Cargar más" asks again for the shifted page and skips nobody (BUG-214)', async () => {
    const person = (i) => ({ username: `m${i}`, fullName: `Miembro ${i}`, role: 'MEMBER', status: 'ACTIVE' })
    const all = Array.from({ length: 41 }, (_, i) => person(i))
    let current = all
    service.getCommunityMembersPageRequest.mockImplementation(async (_id, page) => ({
      items: current.slice(page * 20, page * 20 + 20),
      hasMore: current.length > page * 20 + 20,
    }))
    service.banMemberRequest.mockImplementation(async (_id, username) => {
      current = current.filter((m) => m.username !== username)
      return null
    })
    wrap(<MemberAdminList community={{ id: 'c1', role: 'OWNER' }} />)
    await screen.findByText('Miembro 0')
    fireEvent.click(within_dialog_in(openSheet('Miembro 0'), 'Expulsar'))
    fireEvent.click(within_dialog('Expulsar'))
    await waitFor(() => expect(screen.queryByText('Miembro 0')).toBeNull())
    fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
    expect(await screen.findByText('Miembro 20')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
    expect(await screen.findByText('Miembro 40')).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: /^Opciones de/ })).toHaveLength(40)
    expect(screen.queryByRole('button', { name: 'Cargar más' })).toBeNull()
  })

  it('toggles moderation from the sheet and closes it', async () => {
    service.setMemberRoleRequest.mockResolvedValue(null)
    wrap(<MemberAdminList community={{ id: 'c1', role: 'OWNER' }} />)
    await screen.findByText('Ana')
    fireEvent.click(within_dialog_in(openSheet('Ana'), 'Quitar moderación'))
    await waitFor(() => expect(service.setMemberRoleRequest).toHaveBeenCalledWith('c1', 'ana', 'MEMBER'))
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
  })

  it('shows a clear message when the action is forbidden', async () => {
    service.muteMemberRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 404 }))
    wrap(<MemberAdminList community={{ id: 'c1', role: 'OWNER' }} />)
    await screen.findByText('Ana')
    fireEvent.click(within_dialog_in(openSheet('Ana'), 'Silenciar'))
    expect(await screen.findByText(/no tienes permiso para gestionarlo/)).toBeInTheDocument()
  })
})

function within_dialog_in(dialog, name) {
  return Array.from(dialog.querySelectorAll('button')).find((b) => b.textContent === name)
}

function within_dialog(name) {
  const dialog = screen.getByRole('dialog')
  return Array.from(dialog.querySelectorAll('button')).find((b) => b.textContent === name)
}

describe('BannedList and JoinRequestList', () => {
  beforeEach(() => vi.resetAllMocks())

  it('readmits an expelled member and shows who expelled her', async () => {
    service.getBannedRequest.mockResolvedValue({
      items: [{ id: 'b1', username: 'eva', fullName: 'Eva', bannedAt: '2026-10-20T10:00:00Z', reason: 'spam', bannedBy: 'ana' }],
      nextBefore: null,
    })
    service.unbanMemberRequest.mockResolvedValue(null)
    wrap(<BannedList community={{ id: 'c1' }} />)
    expect(await screen.findByText(/por @ana/)).toBeInTheDocument()
    expect(screen.getByText('Motivo: spam')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Readmitir' }))
    await waitFor(() => expect(service.unbanMemberRequest).toHaveBeenCalledWith('c1', 'eva'))
    await waitFor(() => expect(screen.queryByText('Eva')).toBeNull())
  })

  it('loads the next page with the opaque cursor', async () => {
    service.getBannedRequest
      .mockResolvedValueOnce({ items: [{ id: 'b1', username: 'eva', bannedAt: '2026-10-20T10:00:00Z' }], nextBefore: 'CURSOR' })
      .mockResolvedValueOnce({ items: [{ id: 'b2', username: 'lia', bannedAt: '2026-10-19T10:00:00Z' }], nextBefore: null })
    wrap(<BannedList community={{ id: 'c1' }} />)
    fireEvent.click(await screen.findByRole('button', { name: 'Cargar más' }))
    expect(await screen.findByText('@lia')).toBeInTheDocument()
    expect(service.getBannedRequest).toHaveBeenLastCalledWith('c1', 'CURSOR')
  })

  it('keeps the loaded requests when "Cargar más" fails, and retries', async () => {
    const error = Object.assign(new Error('Cursor no válido'), { status: 400 })
    service.getJoinRequestsRequest
      .mockResolvedValueOnce({ items: [{ id: 'r1', username: 'eva', requestedAt: '2026-10-20T10:00:00Z' }], nextBefore: 'CURSOR' })
      .mockRejectedValueOnce(error)
      .mockResolvedValueOnce({ items: [{ id: 'r2', username: 'lia', requestedAt: '2026-10-19T10:00:00Z' }], nextBefore: null })
    wrap(<JoinRequestList community={{ id: 'c1' }} />)
    fireEvent.click(await screen.findByRole('button', { name: 'Cargar más' }))
    await waitFor(() => expect(service.getJoinRequestsRequest).toHaveBeenCalledTimes(2))
    expect(await screen.findByText('@eva')).toBeInTheDocument()
    expect(document.querySelector('.form-error')).not.toBeNull()
    fireEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
    expect(await screen.findByText('@lia')).toBeInTheDocument()
    expect(document.querySelector('.form-error')).toBeNull()
  })

  it('approves and rejects requests', async () => {
    service.getJoinRequestsRequest.mockResolvedValue({
      items: [
        { id: 'r1', username: 'eva', requestedAt: '2026-10-20T10:00:00Z' },
        { id: 'r2', username: 'lia', requestedAt: '2026-10-20T11:00:00Z' },
      ],
      nextBefore: null,
    })
    service.approveJoinRequest.mockResolvedValue(null)
    service.rejectJoinRequest.mockResolvedValue(null)
    wrap(<JoinRequestList community={{ id: 'c1' }} />)
    await screen.findByText('@eva')
    fireEvent.click(screen.getAllByRole('button', { name: 'Aceptar' })[0])
    await waitFor(() => expect(service.approveJoinRequest).toHaveBeenCalledWith('c1', 'eva'))
    await waitFor(() => expect(screen.queryByText('@eva')).toBeNull())
    fireEvent.click(screen.getByRole('button', { name: 'Rechazar' }))
    await waitFor(() => expect(service.rejectJoinRequest).toHaveBeenCalledWith('c1', 'lia'))
  })
})

describe('CommunityRequestButton', () => {
  beforeEach(() => vi.resetAllMocks())

  it('sends the request and then shows it as sent', async () => {
    service.joinCommunityRequest.mockResolvedValue(null)
    const onRequested = vi.fn()
    render(<CommunityRequestButton communityId="c1" onRequested={onRequested} />)
    fireEvent.click(screen.getByRole('button', { name: 'Solicitar unirse' }))
    const sent = await screen.findByRole('button', { name: 'Solicitud enviada' })
    expect(sent).toBeDisabled()
    expect(onRequested).toHaveBeenCalled()
  })

  it('starts as sent when the backend says there is a pending request', () => {
    render(<CommunityRequestButton communityId="c1" joinRequested />)
    expect(screen.getByRole('button', { name: 'Solicitud enviada' })).toBeDisabled()
  })

  it('shows the cooldown from Retry-After on 429', async () => {
    service.joinCommunityRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 429, retryAfter: 7200 }))
    render(<CommunityRequestButton communityId="c1" />)
    fireEvent.click(screen.getByRole('button', { name: 'Solicitar unirse' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('2 horas')
    expect(screen.getByRole('button', { name: 'Solicitar unirse' })).toBeEnabled()
  })

  it('shows the neutral message on 403 without inventing a reason', async () => {
    service.joinCommunityRequest.mockRejectedValue(Object.assign(new Error('No puedes unirte a esta comunidad'), { status: 403 }))
    render(<CommunityRequestButton communityId="c1" />)
    fireEvent.click(screen.getByRole('button', { name: 'Solicitar unirse' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('No puedes unirte a esta comunidad')
  })
})
