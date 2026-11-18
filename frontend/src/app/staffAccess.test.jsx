import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { QueryClientProvider } from '@tanstack/react-query'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createQueryClient } from '../lib/query/queryClient'
import AuthProvider from '../features/auth/hooks/AuthProvider.jsx'
import { UserProfileProvider } from '../features/users/hooks/UserProfileProvider.jsx'
import { ConversationsProvider } from '../features/messages/components/conversations.provider.jsx'
import { NotificationsProvider } from '../features/notifications/components/notifications.provider.jsx'
import { AppRouter } from './router.jsx'
import * as usersService from '../features/users/services/users.service.js'
import * as authService from '../features/auth/services/auth.service.js'
import * as notificationsService from '../features/notifications/services/notifications.service.js'
import * as messagesService from '../features/messages/services/messages.service.js'
import * as adminService from '../features/admin/services/admin.service.js'
import { useWebSocket } from '../features/messages/hooks/useWebSocket.js'

vi.mock('../features/messages/hooks/useWebSocket.js', () => ({
  useWebSocket: vi.fn(() => ({ sendMessage: vi.fn(), websocketClient: null, websocketConnected: false, websocketStatus: 'disconnected' })),
}))
vi.mock('../features/users/services/users.service.js', () => ({
  getMeRequest: vi.fn(),
  updateUserProfileRequest: vi.fn(),
  getUsersByUsername: vi.fn(),
  getUserByUsername: vi.fn(),
}))
vi.mock('../features/auth/services/auth.service.js', () => ({
  registerRequest: vi.fn(),
  loginRequest: vi.fn(),
  logoutRequest: vi.fn(() => Promise.resolve()),
  verifySessionRequest: vi.fn(() => Promise.resolve(true)),
  refreshTokenRequest: vi.fn(),
  loginWithGoogleRequest: vi.fn(),
  completeGoogleSignupRequest: vi.fn(),
}))
vi.mock('../features/notifications/services/notifications.service.js', () => ({
  getNotificationsRequest: vi.fn(() => Promise.resolve({ items: [], hasMore: false, nextBefore: null })),
  getUnreadCountRequest: vi.fn(() => Promise.resolve(0)),
  markAllNotificationsReadRequest: vi.fn(),
  markNotificationsReadRequest: vi.fn(),
}))
vi.mock('../features/messages/services/messages.service.js', () => ({
  getMyConversationsRequest: vi.fn(() => Promise.resolve({ items: [], hasMore: false, nextBefore: null })),
  getConversationMessagesRequest: vi.fn(),
  getMessagesAfterRequest: vi.fn(),
  markConversationReadRequest: vi.fn(),
  getPrivateConversationRequest: vi.fn(),
  createPrivateConversationRequest: vi.fn(),
  createGroupConversationRequest: vi.fn(),
}))
vi.mock('../features/admin/services/admin.service.js', () => ({
  getAdminReportsRequest: vi.fn(() => Promise.resolve({ items: [], hasMore: false, nextBefore: null })),
  getAdminReportRequest: vi.fn(),
  getAdminStatsRequest: vi.fn(() => Promise.resolve({ generatedAt: new Date().toISOString(), now: { connectedUsers: 2 } })),
  getAdminUsersRequest: vi.fn(() => Promise.resolve({ items: [], nextBefore: null })),
  getAdminInvitesRequest: vi.fn(() => Promise.resolve({ items: [], hasMore: false, nextBefore: null })),
}))
// The other screens are not what is under test: they only have to be mounted or not
vi.mock('../pages/home/Home.jsx', () => ({ default: () => <p>Pantalla de inicio</p> }))
vi.mock('../pages/messages/Messages.jsx', () => ({ default: () => <p>Pantalla de mensajes</p> }))
vi.mock('../shared/ui/NavBar', () => ({ default: () => <nav aria-label="Barra inferior" /> }))

const me = (over = {}) => ({ username: 'someone', role: 'USER', accountType: 'PERSON', ...over })

function Where() {
  return <output data-testid="where">{useLocation().pathname}</output>
}

function renderApp(path) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <QueryClientProvider client={createQueryClient()}>
        <AuthProvider>
          <UserProfileProvider>
            <ConversationsProvider>
              <NotificationsProvider>
                <AppRouter />
                <Where />
              </NotificationsProvider>
            </ConversationsProvider>
          </UserProfileProvider>
        </AuthProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  )
}

const stompEnabledCalls = () => useWebSocket.mock.calls.map(([enabled]) => enabled)

describe('the administration account (STAFF) only has the panel (T45b)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it.each(['/home', '/messages', '/me', '/settings', '/communities/some-club', '/no-such-page'])(
    'redirects %s to the panel and mounts nothing else',
    async (path) => {
      usersService.getMeRequest.mockResolvedValue(me({ username: 'admin-team', role: 'ADMIN', accountType: 'STAFF' }))
      renderApp(path)

      await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent('/admin/status'))
      expect(screen.getByRole('heading', { name: 'Administración' })).toBeInTheDocument()
      expect(screen.getAllByRole('tab').map((tab) => tab.textContent).slice(0, 3)).toEqual(['Estado', 'Usuarias', 'Denuncias'])
      expect(screen.getByRole('tab', { name: 'Estado' })).toHaveAttribute('aria-selected', 'true')
      expect(screen.queryByLabelText('Barra inferior')).not.toBeInTheDocument()
      expect(screen.queryByText('Pantalla de inicio')).not.toBeInTheDocument()
      expect(screen.queryByText('Pantalla de mensajes')).not.toBeInTheDocument()
    },
  )

  it('never opens STOMP and never asks for notifications or chats (they would end in 403)', async () => {
    usersService.getMeRequest.mockResolvedValue(me({ role: 'ADMIN', accountType: 'STAFF' }))
    renderApp('/home')

    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent('/admin/status'))
    // The panel did load its own data, so the providers had every chance to ask for theirs
    await waitFor(() => expect(adminService.getAdminStatsRequest).toHaveBeenCalled())
    expect(stompEnabledCalls().every((enabled) => enabled === false)).toBe(true)
    expect(notificationsService.getUnreadCountRequest).not.toHaveBeenCalled()
    expect(notificationsService.getNotificationsRequest).not.toHaveBeenCalled()
    expect(messagesService.getMyConversationsRequest).not.toHaveBeenCalled()
  })

  it('has «Cerrar sesión» as its only menu', async () => {
    usersService.getMeRequest.mockResolvedValue(me({ role: 'ADMIN', accountType: 'STAFF' }))
    renderApp('/admin')

    fireEvent.click(await screen.findByRole('button', { name: 'Más opciones' }))
    const items = screen.getAllByRole('menuitem')
    expect(items.map((item) => item.textContent)).toEqual(['Cerrar sesión'])

    fireEvent.click(items[0])
    await waitFor(() => expect(authService.logoutRequest).toHaveBeenCalled())
    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent('/access'))
  })

  it('does not open STOMP before it knows who she is', async () => {
    let resolveMe
    usersService.getMeRequest.mockReturnValue(new Promise((resolve) => { resolveMe = resolve }))
    renderApp('/admin/status')

    await waitFor(() => expect(usersService.getMeRequest).toHaveBeenCalled())
    expect(stompEnabledCalls().every((enabled) => enabled === false)).toBe(true)
    expect(adminService.getAdminStatsRequest).not.toHaveBeenCalled()

    resolveMe(me({ role: 'ADMIN', accountType: 'STAFF' }))
    await waitFor(() => expect(adminService.getAdminStatsRequest).toHaveBeenCalled())
    expect(stompEnabledCalls().every((enabled) => enabled === false)).toBe(true)
  })
})

describe('a regular account is not affected by the STAFF gate (T45b)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('opens STOMP, loads notifications and chats and shows the app (also an ADMIN person)', async () => {
    usersService.getMeRequest.mockResolvedValue(me({ role: 'ADMIN', accountType: 'PERSON' }))
    renderApp('/messages')

    expect(await screen.findByText('Pantalla de mensajes')).toBeInTheDocument()
    expect(screen.getByTestId('where')).toHaveTextContent('/messages')
    await waitFor(() => expect(stompEnabledCalls()).toContain(true))
    await waitFor(() => expect(notificationsService.getUnreadCountRequest).toHaveBeenCalled())
    await waitFor(() => expect(messagesService.getMyConversationsRequest).toHaveBeenCalled())
  })

  it('is not left blocked when /me fails: she is treated as a regular account', async () => {
    usersService.getMeRequest.mockRejectedValue(new Error('network'))
    renderApp('/messages')

    expect(await screen.findByText('Pantalla de mensajes')).toBeInTheDocument()
    await waitFor(() => expect(stompEnabledCalls()).toContain(true))
  })

  it('starts an ADMIN person at Estado, and a moderator at the reports (she has no Estado nor Usuarias)', async () => {
    usersService.getMeRequest.mockResolvedValue(me({ role: 'ADMIN', accountType: 'PERSON' }))
    const first = renderApp('/admin')
    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent('/admin/status'))
    first.unmount()

    adminService.getAdminInvitesRequest.mockRejectedValueOnce(Object.assign(new Error('x'), { status: 403 }))
    usersService.getMeRequest.mockResolvedValue(me({ role: 'MODERATOR', accountType: 'PERSON' }))
    renderApp('/admin/status')
    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent('/admin/reports'))
  })

  it('keeps her own panel with its back arrow and without the STAFF chrome', async () => {
    usersService.getMeRequest.mockResolvedValue(me({ role: 'ADMIN', accountType: 'PERSON' }))
    renderApp('/admin/reports')

    expect(await screen.findByRole('heading', { name: 'Denuncias' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Administración' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Volver atrás' })).toBeInTheDocument()
  })
})
