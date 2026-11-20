import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import ConversationsPane from './ConversationsPanel.jsx'
import { ConversationsContext } from '../../../features/messages/hooks/conversations.context'
import { muteChatRequest, unmuteChatRequest } from '../../../features/messages/services/messages.service'

vi.mock('../../../features/messages/services/messages.service', () => ({
  muteChatRequest: vi.fn(),
  unmuteChatRequest: vi.fn(),
}))

function renderPane(props = {}) {
  return render(
    <ConversationsPane
      loadingChats={false}
      errorChats={null}
      chats={[]}
      onEnterChat={vi.fn()}
      onAvatarError={vi.fn()}
      formatMessageTime={() => '10:00'}
      onCreateGroup={vi.fn()}
      creatingGroup={false}
      {...props}
    />,
  )
}

describe('ConversationsPanel', () => {
  it('shows an empty state with guidance when there are no conversations', () => {
    renderPane()

    expect(screen.getByText('Aún no tienes conversaciones.')).toBeInTheDocument()
    expect(screen.getByText(/crea un grupo/)).toBeInTheDocument()
  })

  it('shows the loading skeleton as a labelled status', () => {
    renderPane({ loadingChats: true })

    expect(screen.getByRole('status', { name: 'Cargando conversaciones' })).toBeInTheDocument()
  })

  it('shows the error state instead of the empty one', () => {
    renderPane({ errorChats: 'Fallo de red' })

    expect(screen.getByText('No se pudieron cargar las conversaciones.')).toBeInTheDocument()
    expect(screen.getByText('Fallo de red')).toBeInTheDocument()
    expect(screen.queryByText('Aún no tienes conversaciones.')).not.toBeInTheDocument()
  })

  it('creates a group from the header icon with an accessible name', () => {
    const onCreateGroup = vi.fn()
    renderPane({ onCreateGroup })

    const button = screen.getByRole('button', { name: 'Crear grupo' })
    expect(button.closest('.page-header')).not.toBeNull()
    fireEvent.click(button)
    expect(onCreateGroup).toHaveBeenCalledTimes(1)
  })

  it('shows the unread count as a number, capped at 99+', () => {
    renderPane({
      chats: [
        { id: 'a', type: 'GROUP', name: 'Grupo', lastMsg: 'hola', unreadCount: 3 },
        { id: 'b', type: 'GROUP', name: 'Otro', lastMsg: 'hey', unreadCount: 150 },
        { id: 'c', type: 'GROUP', name: 'Leído', lastMsg: 'ok', unreadCount: 0 },
      ],
    })

    expect(screen.getByRole('img', { name: '3 mensajes sin leer' })).toHaveTextContent('3')
    expect(screen.getByRole('img', { name: '150 mensajes sin leer' })).toHaveTextContent('99+')
    expect(screen.getAllByRole('img', { name: /sin leer/ })).toHaveLength(2)
  })

  it('shows the @username only in private conversations', () => {
    renderPane({
      chats: [
        { id: 'a', type: 'INDIVIDUAL', name: 'Ana Pérez', username: 'ana', lastMsg: 'hola', unreadCount: 0 },
        { id: 'b', type: 'GROUP', name: 'Grupo', username: 'grupo', lastMsg: 'hey', unreadCount: 0 },
      ],
    })

    expect(screen.getByText('@ana')).toBeInTheDocument()
    expect(screen.queryByText('@grupo')).not.toBeInTheDocument()
  })

  describe('mute (T55c, D-049)', () => {
    const chat = { id: 'c1', name: 'Bea', type: 'INDIVIDUAL', unreadCount: 3, lastMsg: 'hola' }

    function renderWithContext(chats, setChatMute = vi.fn()) {
      const onEnterChat = vi.fn()
      render(
        <ConversationsContext.Provider value={{ setChatMute }}>
          <ConversationsPane
            loadingChats={false}
            errorChats={null}
            chats={chats}
            onEnterChat={onEnterChat}
            onAvatarError={vi.fn()}
            formatMessageTime={() => '10:00'}
            onCreateGroup={vi.fn()}
            creatingGroup={false}
          />
        </ConversationsContext.Provider>,
      )
      return { onEnterChat, setChatMute }
    }

    it('a long press (or right click) opens the menu without opening the chat, and mutes it for 8 hours', async () => {
      const state = { muted: true, forever: false, mutedUntil: '2099-01-01T00:00:00Z' }
      muteChatRequest.mockResolvedValue(state)
      const { onEnterChat, setChatMute } = renderWithContext([chat])
      const row = screen.getByRole('button', { name: /Bea/ })

      fireEvent.contextMenu(row, { clientX: 10, clientY: 10 })
      fireEvent.click(screen.getByRole('menuitem', { name: 'Silenciar 8 horas' }))

      expect(muteChatRequest).toHaveBeenCalledWith('c1', '8h')
      await vi.waitFor(() => expect(setChatMute).toHaveBeenCalledWith('c1', state))
      expect(onEnterChat).not.toHaveBeenCalled()
    })

    it('a muted chat shows the crossed bell and its unread count in grey, and offers to unmute', async () => {
      unmuteChatRequest.mockResolvedValue(undefined)
      const { setChatMute } = renderWithContext([{ ...chat, mute: { muted: true, forever: true, mutedUntil: null } }])

      expect(screen.getByRole('img', { name: 'Silenciado' })).toBeInTheDocument()
      expect(screen.getByRole('img', { name: '3 mensajes sin leer' })).toHaveClass('unread-count--muted')

      fireEvent.contextMenu(screen.getByRole('button', { name: /Bea/ }), { clientX: 10, clientY: 10 })
      fireEvent.click(screen.getByRole('menuitem', { name: 'Dejar de silenciar' }))
      expect(unmuteChatRequest).toHaveBeenCalledWith('c1')
      await vi.waitFor(() => expect(setChatMute).toHaveBeenCalledWith('c1', expect.objectContaining({ muted: false })))
    })

    it('a tap still opens the chat, also right after a right click', () => {
      const { onEnterChat } = renderWithContext([chat])
      const row = screen.getByRole('button', { name: /Bea/ })
      fireEvent.click(row)
      expect(onEnterChat).toHaveBeenCalledTimes(1)

      fireEvent.contextMenu(row, { clientX: 10, clientY: 10 })
      fireEvent.keyDown(document, { key: 'Escape' })
      fireEvent.pointerDown(row, { button: 0 })
      fireEvent.click(row)
      expect(onEnterChat).toHaveBeenCalledTimes(2)
    })
  })
})

