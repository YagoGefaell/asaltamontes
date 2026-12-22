import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation, useNavigate, useParams } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

const auth = vi.hoisted(() => ({ sendMessage: vi.fn(() => true) }))
vi.mock('../../features/auth/hooks/useAuth', () => ({
  useAuth: () => ({
    currentUser: { username: 'ana' },
    sendMessage: auth.sendMessage,
    websocketConnected: true,
    websocketStatus: 'connected',
  }),
}))

const service = vi.hoisted(() => ({
  getGroupDetailsRequest: vi.fn(),
  deleteMessageRequest: vi.fn(),
}))
vi.mock('../../features/messages/services/messages.service', () => service)

const users = vi.hoisted(() => ({ blockUserRequest: vi.fn() }))
vi.mock('../../features/users/services/users.service', () => users)

import Messages from './Messages.jsx'
import { ConversationsContext } from '../../features/messages/hooks/conversations.context'

// Profile screen of the navigation tests: only its back arrow matters
function ReportStub() {
  const navigate = useNavigate()
  const { search } = useLocation()
  return (
    <>
      <p>Denuncia {search}</p>
      <button type="button" onClick={() => navigate(-1)}>Atrás</button>
    </>
  )
}

function EventStub() {
  const navigate = useNavigate()
  return (
    <>
      <p>Ficha de la quedada</p>
      <button type="button" onClick={() => navigate(-1)}>Atrás</button>
    </>
  )
}

function ProfileStub() {
  const navigate = useNavigate()
  const { username } = useParams()
  return (
    <>
      <p>Perfil de {username}</p>
      <button type="button" onClick={() => navigate(-1)}>Atrás</button>
    </>
  )
}

describe('Messages (BUG-052)', () => {
  it('clears the active chat when leaving /messages', () => {
    const setActiveChatId = vi.fn()
    const value = {
      chats: [],
      setChats: vi.fn(),
      chatMessages: {},
      setActiveChatId,
      upsertConversation: vi.fn(),
      ensurePrivateConversation: vi.fn(),
      createGroupConversation: vi.fn(),
      loadConversationMessages: vi.fn(),
      loadOlderMessages: vi.fn(),
      historyPaging: {},
      historyError: {},
      loadingChats: false,
      chatsPaging: { hasMore: false, loading: false },
      loadMoreChats: vi.fn(),
      errorChats: null,
      chatError: null,
      clearChatError: vi.fn(),
    }
    const { unmount } = render(
      <MemoryRouter>
        <ConversationsContext.Provider value={value}><Messages /></ConversationsContext.Provider>
      </MemoryRouter>,
    )
    expect(setActiveChatId).not.toHaveBeenCalled()

    unmount()

    expect(setActiveChatId).toHaveBeenCalledWith(null)
  })

  describe('opened by a push notification (T42c)', () => {
    const chat = { id: 'c1', type: 'GROUP', name: 'Trail Vigo', avatar: 'T', unreadCount: 0 }

    function renderLink(search, chats) {
      window.HTMLElement.prototype.scrollIntoView = vi.fn()
      service.getGroupDetailsRequest.mockResolvedValue({ canModerateMessages: false })
      const loadConversationMessages = vi.fn().mockResolvedValue(undefined)
      const value = {
        chats,
        setChats: vi.fn(),
        chatMessages: { c1: [{ id: 'm1', senderUsername: 'bea', content: 'hola desde el aviso', sentAt: '2026-10-22T10:00:00Z' }] },
        setActiveChatId: vi.fn(),
        upsertConversation: vi.fn(),
        ensurePrivateConversation: vi.fn(),
        createGroupConversation: vi.fn(),
        loadConversationMessages,
        loadOlderMessages: vi.fn(),
        historyPaging: { c1: { hasMore: false } },
        historyError: {},
        loadingChats: false,
        chatsPaging: { hasMore: false, loading: false },
        loadMoreChats: vi.fn(),
        errorChats: null,
        chatError: null,
        clearChatError: vi.fn(),
      }
      const tree = (list) => (
        <MemoryRouter initialEntries={['/messages' + search]}>
          <ConversationsContext.Provider value={{ ...value, chats: list }}><Messages /></ConversationsContext.Provider>
        </MemoryRouter>
      )
      const view = render(tree(chats))
      return { ...view, rerenderWith: (list) => view.rerender(tree(list)), loadConversationMessages }
    }

    it('opens the chat named by ?conversation= and loads its messages', async () => {
      const { loadConversationMessages } = renderLink('?conversation=c1', [chat])

      expect(await screen.findByText('hola desde el aviso')).toBeInTheDocument()
      expect(loadConversationMessages).toHaveBeenCalledWith('c1')
    })

    it('waits for the chat list when the window was opened by the tap, then opens the chat', async () => {
      const { rerenderWith } = renderLink('?conversation=c1', [])
      expect(screen.queryByText('hola desde el aviso')).not.toBeInTheDocument()

      rerenderWith([chat])

      expect(await screen.findByText('hola desde el aviso')).toBeInTheDocument()
    })

    it('shows the chat list when that conversation is not hers', async () => {
      const { loadConversationMessages } = renderLink('?conversation=otra', [chat])

      expect(await screen.findByText('Trail Vigo')).toBeInTheDocument()
      expect(loadConversationMessages).not.toHaveBeenCalled()
    })
  })

  describe('moderation delete (T20d)', () => {
    const chat = { id: 'c1', type: 'GROUP', name: 'Comunidad', avatar: 'C', unreadCount: 0 }
    const messages = [
      { id: 'm1', senderUsername: 'bea', content: 'hola', sentAt: '2026-10-22T10:00:00Z' },
      { id: 'm2', senderUsername: 'ana', content: 'mío', sentAt: '2026-10-22T10:01:00Z' },
    ]

    // Long press / right click on the bubble opens its menu (T29ac)
    // «Eliminar» on someone else's message needs the moderation role, which arrives with the group details: wait for
    // it instead of assuming it is there (it failed in CI when the details came after the long press)
    async function chooseDelete(text) {
      fireEvent.contextMenu(await screen.findByText(text))
      fireEvent.click(await screen.findByRole('menuitem', { name: 'Eliminar' }))
    }

    function renderOpenChat(canModerateMessages) {
      window.HTMLElement.prototype.scrollIntoView = vi.fn()
      service.getGroupDetailsRequest.mockResolvedValue({ canModerateMessages })
      const markMessageDeleted = vi.fn()
      const value = {
        chats: [chat],
        setChats: vi.fn(),
        chatMessages: { c1: messages },
        setActiveChatId: vi.fn(),
        upsertConversation: vi.fn(),
        ensurePrivateConversation: vi.fn(),
        createGroupConversation: vi.fn(),
        loadConversationMessages: vi.fn().mockResolvedValue(undefined),
        loadOlderMessages: vi.fn(),
        historyPaging: { c1: { hasMore: false } },
        historyError: {},
        loadingChats: false,
        chatsPaging: { hasMore: false, loading: false },
        loadMoreChats: vi.fn(),
        errorChats: null,
        chatError: null,
        clearChatError: vi.fn(),
        markMessageDeleted,
      }
      render(
        <MemoryRouter initialEntries={[{ pathname: '/messages', state: { selectedConversation: { conversationId: 'c1', type: 'GROUP' } } }]}>
          <ConversationsContext.Provider value={value}><Messages /></ConversationsContext.Provider>
        </MemoryRouter>,
      )
      return markMessageDeleted
    }

    it('confirms with a modal and deletes the message', async () => {
      service.deleteMessageRequest.mockResolvedValue(undefined)
      const markMessageDeleted = renderOpenChat(true)

      await chooseDelete('hola')
      expect(service.deleteMessageRequest).not.toHaveBeenCalled()
      expect(screen.getByText(/historial de moderación/)).toBeInTheDocument()
      fireEvent.click(await screen.findByRole('button', { name: 'Eliminar' }))

      await waitFor(() => expect(service.deleteMessageRequest).toHaveBeenCalledWith('c1', 'm1'))
      await waitFor(() => expect(markMessageDeleted).toHaveBeenCalledWith({ conversationId: 'c1', messageId: 'm1', reason: 'MODERATION' }))
    })

    it('shows the server reason when the hierarchy forbids it', async () => {
      service.deleteMessageRequest.mockRejectedValue(new Error('Solo la propietaria puede borrar mensajes de la moderación'))
      const markMessageDeleted = renderOpenChat(true)

      await chooseDelete('hola')
      fireEvent.click(await screen.findByRole('button', { name: 'Eliminar' }))

      expect(await screen.findByText('Solo la propietaria puede borrar mensajes de la moderación')).toBeInTheDocument()
      expect(markMessageDeleted).not.toHaveBeenCalled()
    })

    it('offers a member to delete only her own messages (D-030)', async () => {
      service.deleteMessageRequest.mockResolvedValue(undefined)
      const markMessageDeleted = renderOpenChat(false)
      await waitFor(() => expect(service.getGroupDetailsRequest).toHaveBeenCalled())

      fireEvent.contextMenu(await screen.findByText('hola'))
      expect(screen.queryByRole('menuitem', { name: 'Eliminar' })).not.toBeInTheDocument()
      fireEvent.keyDown(document, { key: 'Escape' })

      await chooseDelete('mío')
      expect(screen.getByText('Se eliminará para todas las participantes del chat.')).toBeInTheDocument()
      fireEvent.click(await screen.findByRole('button', { name: 'Eliminar' }))

      await waitFor(() => expect(service.deleteMessageRequest).toHaveBeenCalledWith('c1', 'm2'))
      await waitFor(() => expect(markMessageDeleted).toHaveBeenCalledWith({ conversationId: 'c1', messageId: 'm2', reason: 'AUTHOR' }))
    })
  })

  describe('Solo la moderación puede escribir (T37)', () => {
    const chat = { id: 'c1', type: 'GROUP', name: 'Comunidad', avatar: 'C', unreadCount: 0 }
    const base = {
      chats: [chat], setChats: vi.fn(), setActiveChatId: vi.fn(), upsertConversation: vi.fn(),
      ensurePrivateConversation: vi.fn(), createGroupConversation: vi.fn(),
      loadConversationMessages: vi.fn().mockResolvedValue(undefined), loadOlderMessages: vi.fn(),
      historyPaging: { c1: { hasMore: false } }, historyError: {}, loadingChats: false,
      chatsPaging: { hasMore: false, loading: false }, loadMoreChats: vi.fn(), errorChats: null,
      chatError: null, clearChatError: vi.fn(), markMessageDeleted: vi.fn(),
    }
    const tree = (messages) => (
      <MemoryRouter initialEntries={[{ pathname: '/messages', state: { selectedConversation: { conversationId: 'c1', type: 'GROUP' } } }]}>
        <ConversationsContext.Provider value={{ ...base, chatMessages: { c1: messages } }}><Messages /></ConversationsContext.Provider>
      </MemoryRouter>
    )

    it('replaces the composer when the chat says she cannot write, and asks again when the mode changes', async () => {
      window.HTMLElement.prototype.scrollIntoView = vi.fn()
      const hello = { id: 'm1', senderUsername: 'bea', content: 'hola', sentAt: '2026-10-22T10:00:00Z' }
      service.getGroupDetailsRequest.mockResolvedValue({
        canWrite: false, writeMode: 'STAFF', origin: { type: 'COMMUNITY', slug: 'c', name: 'Comunidad' },
      })
      const { rerender } = render(tree([hello]))

      expect(await screen.findByText('Solo la moderación puede escribir en este chat')).toBeInTheDocument()
      expect(screen.queryByLabelText('Mensaje')).not.toBeInTheDocument()

      // The moderation opens it again: the system message arrives and the composer comes back
      service.getGroupDetailsRequest.mockResolvedValue({ canWrite: true, writeMode: 'ALL', origin: { type: 'COMMUNITY' } })
      rerender(tree([hello, {
        id: 'm2', type: 'SYSTEM', content: 'Ahora todas pueden escribir en este chat', sentAt: '2026-10-22T10:01:00Z',
        systemPayload: { action: 'WRITE_MODE_CHANGED', writeMode: 'ALL' },
      }]))
      expect(await screen.findByLabelText('Mensaje')).toBeInTheDocument()
    })

    it('an archived community chat says so instead of showing the composer, with no error (T65c)', async () => {
      window.HTMLElement.prototype.scrollIntoView = vi.fn()
      service.getGroupDetailsRequest.mockResolvedValue({
        canWrite: false, archived: true, writeMode: 'ALL', origin: { type: 'COMMUNITY', slug: 'c', name: 'Comunidad' },
      })
      render(tree([]))

      expect(await screen.findByText('Este chat está archivado')).toBeInTheDocument()
      expect(screen.queryByLabelText('Mensaje')).not.toBeInTheDocument()
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })
  })

  describe('leaving a chat (T29v)', () => {
    const chat = { id: 'c1', type: 'GROUP', name: 'Trail Vigo', avatar: 'T', unreadCount: 0 }

    function renderFrom(entries, index, details = { canModerateMessages: false }) {
      window.HTMLElement.prototype.scrollIntoView = vi.fn()
      service.getGroupDetailsRequest.mockResolvedValue(details)
      const value = {
        chats: [chat],
        setChats: vi.fn(),
        chatMessages: { c1: [{ id: 'm1', senderUsername: 'bea', content: 'hola', sentAt: '2026-10-22T10:00:00Z' }] },
        setActiveChatId: vi.fn(),
        upsertConversation: vi.fn(),
        ensurePrivateConversation: vi.fn(),
        createGroupConversation: vi.fn(),
        loadConversationMessages: vi.fn().mockResolvedValue(undefined),
        loadOlderMessages: vi.fn(),
        historyPaging: { c1: { hasMore: false } },
        historyError: {},
        loadingChats: false,
        chatsPaging: { hasMore: false, loading: false },
        loadMoreChats: vi.fn(),
        errorChats: null,
        chatError: null,
        clearChatError: vi.fn(),
      }
      render(
        <MemoryRouter initialEntries={entries} initialIndex={index}>
          <ConversationsContext.Provider value={value}>
            <Routes>
              <Route path="/communities" element={<p>Pestaña Comunidades</p>} />
              <Route path="/messages" element={<Messages />} />
              <Route path="/users/:username" element={<ProfileStub />} />
              <Route path="/report" element={<ReportStub />} />
              <Route path="/events/:eventId" element={<EventStub />} />
            </Routes>
          </ConversationsContext.Provider>
        </MemoryRouter>,
      )
    }

    const openChat = { pathname: '/messages', state: { selectedConversation: { conversationId: 'c1', type: 'GROUP' } } }

    it('comes back to the same chat from the profile of an author, and leaving it still goes where it was opened from', async () => {
      renderFrom(['/communities', openChat], 1)

      fireEvent.click(await screen.findByRole('button', { name: 'Ver perfil de bea' }))
      expect(await screen.findByText('Perfil de bea')).toBeInTheDocument()

      fireEvent.click(screen.getByRole('button', { name: 'Atrás' }))
      expect(await screen.findByRole('button', { name: 'Ver perfil de bea' })).toBeInTheDocument()

      fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
      expect(await screen.findByText('Pestaña Comunidades')).toBeInTheDocument()
    })

    it('a quedada chat opens its quedada from the subtitle, and «Atrás» comes back to the chat (T108)', async () => {
      const origin = { type: 'EVENT', id: 'e-1', name: 'Trail Vigo', startsAt: '2026-12-22T08:30:00Z', timezone: 'Europe/Madrid' }
      renderFrom(['/communities', openChat], 1, { canModerateMessages: false, origin })

      fireEvent.click(await screen.findByRole('link', { name: /^Quedada · 22 / }))
      expect(await screen.findByText('Ficha de la quedada')).toBeInTheDocument()

      fireEvent.click(screen.getByRole('button', { name: 'Atrás' }))
      expect(await screen.findByRole('link', { name: /^Quedada · 22 / })).toBeInTheDocument()
    })

    it('reports a message from its menu on its own screen and comes back to the same chat (T68)', async () => {
      renderFrom(['/communities', openChat], 1)

      fireEvent.contextMenu(await screen.findByText('hola'))
      fireEvent.click(screen.getByRole('menuitem', { name: 'Denunciar' }))
      expect(await screen.findByText('Denuncia ?type=MESSAGE&target=m1')).toBeInTheDocument()

      fireEvent.click(screen.getByRole('button', { name: 'Atrás' }))
      expect(await screen.findByText('hola')).toBeInTheDocument()
      fireEvent.click(screen.getByRole('button', { name: 'Volver' }))
      expect(await screen.findByText('Pestaña Comunidades')).toBeInTheDocument()
    })

    it('opened from the chat list, comes back to the chat from a profile and leaving it shows the list', async () => {
      renderFrom(['/communities', '/messages'], 1)

      fireEvent.click(await screen.findByText('Trail Vigo'))
      fireEvent.click(await screen.findByRole('button', { name: 'Ver perfil de bea' }))
      fireEvent.click(await screen.findByRole('button', { name: 'Atrás' }))
      fireEvent.click(await screen.findByRole('button', { name: 'Volver' }))

      await waitFor(() => expect(screen.queryByRole('button', { name: 'Volver' })).not.toBeInTheDocument())
      expect(screen.getByText('Trail Vigo')).toBeInTheDocument()
      expect(screen.queryByText('Pestaña Comunidades')).not.toBeInTheDocument()
    })

    it('goes back to the screen it was opened from', async () => {
      renderFrom(['/communities', openChat], 1)

      fireEvent.click(await screen.findByRole('button', { name: 'Volver' }))

      expect(await screen.findByText('Pestaña Comunidades')).toBeInTheDocument()
    })

    it('as the first screen of the app (a notification, then a replace), goes to the chat list, not nowhere (T71)', async () => {
      // BrowserRouter keeps idx 0 on the first entry, also after a replace that changed its key
      window.history.replaceState({ idx: 0, key: 'r3pl4c' }, '')
      try {
        renderFrom(['/communities', openChat], 1)
        fireEvent.click(await screen.findByRole('button', { name: 'Volver' }))
        await waitFor(() => expect(screen.queryByRole('button', { name: 'Volver' })).not.toBeInTheDocument())
        expect(screen.queryByText('Pestaña Comunidades')).not.toBeInTheDocument()
      } finally {
        window.history.replaceState(null, '')
      }
    })

    it('opened directly by URL, goes to the chat list', async () => {
      renderFrom([openChat], 0)

      fireEvent.click(await screen.findByRole('button', { name: 'Volver' }))

      await waitFor(() => expect(screen.queryByRole('button', { name: 'Volver' })).not.toBeInTheDocument())
      expect(screen.queryByText('Pestaña Comunidades')).not.toBeInTheDocument()
    })
  })

  describe('first message to a user without a conversation (BUG-054)', () => {
    function renderNewChat(ensurePrivateConversation, selectedConversation = { username: 'bea' }) {
      window.HTMLElement.prototype.scrollIntoView = vi.fn()
      const value = {
        chats: [], setChats: vi.fn(), chatMessages: {}, setActiveChatId: vi.fn(),
        upsertConversation: vi.fn(), ensurePrivateConversation, createGroupConversation: vi.fn(),
        loadConversationMessages: vi.fn().mockResolvedValue(undefined), loadOlderMessages: vi.fn(),
        historyPaging: {}, historyError: {}, loadingChats: false,
        chatsPaging: { hasMore: false, loading: false }, loadMoreChats: vi.fn(),
        errorChats: null, chatError: null, clearChatError: vi.fn(),
      }
      render(
        <MemoryRouter initialEntries={[{ pathname: '/messages', state: { selectedConversation } }]}>
          <ConversationsContext.Provider value={value}><Messages /></ConversationsContext.Provider>
        </MemoryRouter>,
      )
    }

    it('shows the error and keeps the draft when creating the conversation fails', async () => {
      renderNewChat(vi.fn().mockRejectedValue(new Error('Error creando conversación')))
      const input = await screen.findByLabelText('Mensaje')
      fireEvent.change(input, { target: { value: 'hola' } })
      fireEvent.click(screen.getByRole('button', { name: 'Enviar mensaje' }))

      expect(await screen.findByText('Error creando conversación')).toBeInTheDocument()
      expect(input).toHaveValue('hola')
    })

    it('publishes the message once when send is triggered twice while the conversation is being created', async () => {
      auth.sendMessage.mockClear()
      let resolveEnsure
      const ensure = vi.fn(() => new Promise((resolve) => { resolveEnsure = resolve }))
      renderNewChat(ensure)
      const input = await screen.findByLabelText('Mensaje')
      fireEvent.change(input, { target: { value: 'hola' } })
      const send = screen.getByRole('button', { name: 'Enviar mensaje' })
      fireEvent.click(send)
      fireEvent.click(send)
      resolveEnsure({ id: 'c9', type: 'INDIVIDUAL', name: 'bea', avatar: 'B', unreadCount: 0 })

      await waitFor(() => expect(auth.sendMessage).toHaveBeenCalledTimes(1))
      expect(ensure).toHaveBeenCalledTimes(1)
    })

    it('opened from a profile, is titled by her full name and still written to her username (T108)', async () => {
      const ensure = vi.fn().mockResolvedValue({ id: 'c9', type: 'INDIVIDUAL', name: 'Bea Souto', username: 'bea', avatar: 'B', unreadCount: 0 })
      renderNewChat(ensure, { username: 'bea', fullName: 'Bea Souto' })

      expect(await screen.findByText('Bea Souto')).toBeInTheDocument()
      expect(screen.getByText('@bea', { selector: '.chat-status' })).toBeInTheDocument()
      const input = screen.getByLabelText('Mensaje')
      fireEvent.change(input, { target: { value: 'hola' } })
      fireEvent.click(screen.getByRole('button', { name: 'Enviar mensaje' }))

      await waitFor(() => expect(ensure).toHaveBeenCalledWith(expect.objectContaining({ username: 'bea', name: 'Bea Souto' })))
    })
  })

  describe('message requests (T130)', () => {
    const request = { id: 'r1', type: 'INDIVIDUAL', name: 'Carla Pena', username: 'carla', avatar: 'C', unreadCount: 0, lastMsg: 'hola', request: true }
    const link = { id: 'm1', senderUsername: 'carla', content: 'mira https://example.com', sentAt: '2026-12-22T10:00:00Z' }
    const base = (overrides = {}) => ({
      chats: [], setChats: vi.fn(), chatMessages: {}, setActiveChatId: vi.fn(), upsertConversation: vi.fn(),
      ensurePrivateConversation: vi.fn(), createGroupConversation: vi.fn(),
      loadConversationMessages: vi.fn().mockResolvedValue(undefined), loadOlderMessages: vi.fn(),
      historyPaging: {}, historyError: {}, loadingChats: false,
      chatsPaging: { hasMore: false, loading: false }, loadMoreChats: vi.fn(), errorChats: null,
      chatError: null, clearChatError: vi.fn(), markMessageDeleted: vi.fn(),
      requests: [], requestsPaging: { hasMore: false, loading: false }, loadMoreRequests: vi.fn(), requestCount: 0,
      requestFlags: {}, acceptRequest: vi.fn().mockResolvedValue(undefined), deleteRequest: vi.fn().mockResolvedValue(undefined),
      forgetRequest: vi.fn(),
      ...overrides,
    })
    const renderWith = (value, entry = '/messages') => render(
      <MemoryRouter initialEntries={[entry]}>
        <Routes>
          <Route path="/messages" element={<ConversationsContext.Provider value={value}><Messages /></ConversationsContext.Provider>} />
          <Route path="/report" element={<ReportStub />} />
        </Routes>
      </MemoryRouter>,
    )

    it('shows no Solicitudes row without requests', () => {
      renderWith(base())
      expect(screen.queryByText('Solicitudes')).not.toBeInTheDocument()
    })

    it('lists the requests apart, behind their row, with the same rows as the chats', () => {
      renderWith(base({ requests: [request], requestCount: 1 }))
      expect(screen.queryByText('Carla Pena')).not.toBeInTheDocument()
      expect(screen.getByRole('img', { name: '1 solicitud' })).toBeInTheDocument()

      fireEvent.click(screen.getByText('Solicitudes'))
      expect(screen.getByRole('heading', { name: 'Solicitudes' })).toBeInTheDocument()
      expect(screen.getByText('Carla Pena')).toBeInTheDocument()
    })

    it('opens a request with its actions in place of the composer and the link as text', async () => {
      window.HTMLElement.prototype.scrollIntoView = vi.fn()
      const value = base({ requests: [request], requestCount: 1, requestFlags: { r1: { request: true, awaitingAcceptance: false } }, chatMessages: { r1: [link] }, historyPaging: { r1: { hasMore: false } } })
      renderWith(value, '/messages?conversation=r1')

      expect(await screen.findByRole('button', { name: 'Aceptar' })).toBeInTheDocument()
      expect(screen.queryByLabelText('Mensaje')).not.toBeInTheDocument()
      expect(screen.getByText('mira https://example.com')).toBeInTheDocument()
      expect(screen.queryByRole('link', { name: /example\.com/ })).not.toBeInTheDocument()

      fireEvent.click(screen.getByRole('button', { name: 'Aceptar' }))
      await waitFor(() => expect(value.acceptRequest).toHaveBeenCalledWith('r1'))
    })

    it('deletes a request after confirming', async () => {
      window.HTMLElement.prototype.scrollIntoView = vi.fn()
      const value = base({ requests: [request], requestCount: 1, requestFlags: { r1: { request: true, awaitingAcceptance: false } }, chatMessages: { r1: [link] }, historyPaging: { r1: { hasMore: false } } })
      renderWith(value, '/messages?conversation=r1')

      fireEvent.click(await screen.findByRole('button', { name: 'Eliminar' }))
      const sheet = await screen.findByRole('dialog', { name: '¿Eliminar la solicitud?' })
      fireEvent.click(within(sheet).getByRole('button', { name: 'Eliminar' }))
      await waitFor(() => expect(value.deleteRequest).toHaveBeenCalledWith('r1'))
    })

    it('blocks whoever sent the request from its menu', async () => {
      window.HTMLElement.prototype.scrollIntoView = vi.fn()
      users.blockUserRequest.mockResolvedValue(undefined)
      const value = base({ requests: [request], requestCount: 1, requestFlags: { r1: { request: true, awaitingAcceptance: false } }, chatMessages: { r1: [link] }, historyPaging: { r1: { hasMore: false } } })
      renderWith(value, '/messages?conversation=r1')

      fireEvent.click(await screen.findByRole('button', { name: 'Más opciones de la solicitud' }))
      fireEvent.click(screen.getByRole('menuitem', { name: 'Bloquear' }))
      await waitFor(() => expect(users.blockUserRequest).toHaveBeenCalledWith('carla'))
      expect(value.forgetRequest).toHaveBeenCalledWith('r1')
    })

    it('reports whoever sent the request from its menu', async () => {
      window.HTMLElement.prototype.scrollIntoView = vi.fn()
      const value = base({ requests: [request], requestCount: 1, requestFlags: { r1: { request: true, awaitingAcceptance: false } }, chatMessages: { r1: [link] }, historyPaging: { r1: { hasMore: false } } })
      renderWith(value, '/messages?conversation=r1')

      fireEvent.click(await screen.findByRole('button', { name: 'Más opciones de la solicitud' }))
      fireEvent.click(screen.getByRole('menuitem', { name: 'Denunciar' }))
      expect(await screen.findByText(/Denuncia .*type=USER.*target=carla/)).toBeInTheDocument()
    })

    it('tells whoever sent it, after her one message, that she will write more once it is accepted', async () => {
      window.HTMLElement.prototype.scrollIntoView = vi.fn()
      const mine = { id: 'c2', type: 'INDIVIDUAL', name: 'Bea', username: 'bea', avatar: 'B', unreadCount: 0, awaitingAcceptance: true }
      const sent = { id: 'm2', senderUsername: 'ana', content: 'hola, ¿corremos?', sentAt: '2026-12-22T10:00:00Z' }
      const flags = { c2: { request: false, awaitingAcceptance: true } }
      const tree = (value) => (
        <MemoryRouter initialEntries={['/messages?conversation=c2']}>
          <ConversationsContext.Provider value={value}><Messages /></ConversationsContext.Provider>
        </MemoryRouter>
      )
      const { rerender } = render(tree(base({ chats: [mine], requestFlags: flags, chatMessages: { c2: [] }, historyPaging: { c2: { hasMore: false } } })))
      expect(await screen.findByLabelText('Mensaje')).toBeInTheDocument()
      expect(screen.queryByText('Podrás escribir más cuando acepte tu mensaje.')).not.toBeInTheDocument()

      rerender(tree(base({ chats: [mine], requestFlags: flags, chatMessages: { c2: [sent] }, historyPaging: { c2: { hasMore: false } } })))
      expect(await screen.findByText('Podrás escribir más cuando acepte tu mensaje.')).toBeInTheDocument()

      // Accepted: the notice goes away by itself
      rerender(tree(base({ chats: [mine], requestFlags: { c2: { request: false, awaitingAcceptance: false } }, chatMessages: { c2: [sent] }, historyPaging: { c2: { hasMore: false } } })))
      await waitFor(() => expect(screen.queryByText('Podrás escribir más cuando acepte tu mensaje.')).not.toBeInTheDocument())
    })
  })
})
