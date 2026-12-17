import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import CommunitySettingsMenu from './CommunitySettingsMenu.jsx'
import { useCommunityDetail } from '../../features/communities/hooks/useCommunityDetail'
import { getCommunityChatRequest } from '../../features/communities/services/communities.service'

vi.mock('../../features/communities/hooks/useCommunityDetail', () => ({ useCommunityDetail: vi.fn() }))
vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ currentUser: { username: 'ana' } }) }))
vi.mock('../../features/communities/hooks/useVerificationRequest', () => ({
  useVerificationRequest: () => ({ request: null, loading: false }),
  verificationState: () => 'none',
}))
vi.mock('../../features/communities/services/communities.service', () => ({
  deleteCommunityRequest: vi.fn(),
  getCommunityChatRequest: vi.fn(),
}))

function MessagesProbe() {
  return <p data-testid="messages-state">{JSON.stringify(useLocation().state)}</p>
}

const open = (community) => {
  useCommunityDetail.mockReturnValue({ community: { id: 'c1', slug: 'cabras', name: 'Cabras', ...community }, loading: false })
  render(
    <MemoryRouter initialEntries={['/communities/cabras/settings']}>
      <Routes>
        <Route path="/communities/:slug/settings" element={<CommunitySettingsMenu />} />
        <Route path="/communities/:slug" element={<p>Ficha</p>} />
        <Route path="/messages" element={<MessagesProbe />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('CommunitySettingsMenu: archived chat (T65c)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getCommunityChatRequest.mockResolvedValue({ conversationId: 'chat-1' })
  })

  it('a member still in the archived chat sees only «Chat archivado», which opens it read only', async () => {
    open({ role: 'MEMBER', archivedChat: true })

    const row = await screen.findByRole('link', { name: /Chat archivado/ })
    expect(getCommunityChatRequest).toHaveBeenCalledWith('c1')
    expect(screen.queryByText('Editar comunidad')).not.toBeInTheDocument()
    expect(screen.queryByText('Borrar comunidad')).not.toBeInTheDocument()

    fireEvent.click(row)
    const state = JSON.parse((await screen.findByTestId('messages-state')).textContent)
    expect(state).toEqual({
      selectedConversation: expect.objectContaining({ conversationId: 'chat-1', type: 'GROUP', displayName: 'Cabras', archived: true }),
    })
  })

  it('the staff see it next to their settings', async () => {
    open({ role: 'MODERATOR', archivedChat: true })
    expect(await screen.findByRole('link', { name: /Chat archivado/ })).toBeInTheDocument()
    expect(screen.getByText('Editar comunidad')).toBeInTheDocument()
  })

  it('without an archived chat there is no row and no request', () => {
    open({ role: 'OWNER', archivedChat: false })
    expect(screen.getByText('Editar comunidad')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Chat archivado/ })).not.toBeInTheDocument()
    expect(getCommunityChatRequest).not.toHaveBeenCalled()
  })

  it('a plain member without an archived chat goes back to the community', async () => {
    open({ role: 'MEMBER', archivedChat: false })
    await waitFor(() => expect(screen.getByText('Ficha')).toBeInTheDocument())
  })
})

describe('CommunitySettingsMenu: coordinators (T76, Yago in PR 510)', () => {
  beforeEach(() => vi.clearAllMocks())

  it('the staff of a verified community find how its coordinators are designated', () => {
    open({ role: 'MODERATOR', verified: true })
    expect(screen.getByRole('link', { name: /Cómo se designan las coordinadoras/ })).toHaveAttribute('href', '/legal/coordinadoras')
    // T69c-2: and the figures of the community, in its settings (not on its page)
    expect(screen.getByRole('link', { name: /Cifras de la comunidad/ })).toHaveAttribute('href', '/communities/cabras/settings/figures')
  })

  it('a community without the seal does not show it', () => {
    open({ role: 'OWNER', verified: false })
    expect(screen.getByText('Editar comunidad')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Cómo se designan las coordinadoras/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Cifras de la comunidad/ })).not.toBeInTheDocument()
  })
})
