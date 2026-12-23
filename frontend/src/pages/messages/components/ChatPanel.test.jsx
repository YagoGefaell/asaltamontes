import { act, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ChatPane from './ChatPanel.jsx'
import { groupSubtitle } from '../../../features/messages/utils/groupSubtitle'
import { intlLocale } from '../../../i18n/locale.js'

function renderPanel(props = {}) {
  return render(
    <ChatPane
      selectedChat={{ id: 1, name: 'Bea', type: 'INDIVIDUAL' }}
      currentMessages={[]}
      currentUsername="ana"
      draftMessage=""
      onDraftChange={vi.fn()}
      onSendMessage={vi.fn()}
      onLeaveChat={vi.fn()}
      onOpenUserProfile={vi.fn()}
      onSelectedAvatarError={vi.fn()}
      websocketConnected
      {...props}
    />,
  )
}

describe('ChatPanel', () => {
  it('has no report menu in the header: reporting lives in the profile and the group info', () => {
    renderPanel()

    expect(screen.queryByRole('button', { name: 'Más opciones' })).not.toBeInTheDocument()
  })

  it('opens her profile from a title button reachable by keyboard (BUG-171)', () => {
    const onOpenUserProfile = vi.fn()
    renderPanel({ onOpenUserProfile })

    fireEvent.click(screen.getByRole('button', { name: /Bea/ }))

    expect(onOpenUserProfile).toHaveBeenCalledWith(expect.objectContaining({ name: 'Bea' }), expect.anything())
  })

  it('opens the group info from the title button of a group (BUG-171)', () => {
    const onOpenGroupInfo = vi.fn()
    renderPanel({ selectedChat: { id: 2, name: 'Grupo Pirineo', type: 'GROUP' }, onOpenGroupInfo })

    fireEvent.click(screen.getByRole('button', { name: /Grupo Pirineo/ }))

    expect(onOpenGroupInfo).toHaveBeenCalled()
  })

  it('limits the input to the backend maximum of 2000 characters', () => {
    renderPanel()

    expect(screen.getByLabelText('Mensaje')).toHaveAttribute('maxLength', '2000')
  })

  it('shows the character counter only near the limit', () => {
    const { rerender } = renderPanel({ draftMessage: 'hola' })
    expect(screen.queryByText(/\/2000$/)).not.toBeInTheDocument()

    rerender(
      <ChatPane
        selectedChat={{ id: 1, name: 'Bea', type: 'INDIVIDUAL' }}
        currentMessages={[]}
        currentUsername="ana"
        draftMessage={'x'.repeat(1850)}
        onDraftChange={vi.fn()}
        onSendMessage={vi.fn()}
        onLeaveChat={vi.fn()}
        onOpenUserProfile={vi.fn()}
        onSelectedAvatarError={vi.fn()}
        websocketConnected
        />,
    )
    expect(screen.getByText('1850/2000')).toBeInTheDocument()
  })

  it('shows the reason when the server rejects a message', () => {
    renderPanel({ sendError: 'No tienes permiso para escribir en este chat' })

    expect(screen.getByRole('alert')).toHaveTextContent('No tienes permiso para escribir en este chat')
  })

  it('shows a retry instead of the empty-chat text when the history failed (BUG-061)', () => {
    const onRetryHistory = vi.fn()
    renderPanel({ historyStatus: 'error', onRetryHistory })

    expect(screen.queryByText(/Empieza la conversación/)).not.toBeInTheDocument()
    expect(screen.getByText(/No se pudo cargar la conversación/)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(onRetryHistory).toHaveBeenCalledTimes(1)
  })

  it('does not show the empty-chat text while the history is loading (BUG-061)', () => {
    renderPanel({ historyStatus: 'loading' })

    expect(screen.queryByText(/Empieza la conversación/)).not.toBeInTheDocument()
    expect(screen.getByRole('status', { name: 'Cargando mensajes' })).toBeInTheDocument()
  })

  it('shows the empty-chat text only when the history loaded with no messages', () => {
    renderPanel({ historyStatus: 'loaded' })

    expect(screen.getByText('Empieza la conversación con @Bea')).toBeInTheDocument()
  })

  it('addresses the empty private chat by username, not by display name (BUG-204)', () => {
    renderPanel({ historyStatus: 'loaded', selectedChat: { id: 1, name: 'Bea García', username: 'bea', type: 'INDIVIDUAL' } })

    expect(screen.getByText('Empieza la conversación con @bea')).toBeInTheDocument()
  })

  it('does not address a quedada or group chat with @ when it is empty (BUG-204)', () => {
    renderPanel({ historyStatus: 'loaded', selectedChat: { id: 2, name: 'Cuestas en Castrelos', type: 'GROUP' } })

    expect(screen.getByText('Aún no hay mensajes')).toBeInTheDocument()
    expect(screen.getByText('Escribe el primer mensaje abajo.')).toBeInTheDocument()
    expect(screen.queryByText(/@Cuestas en Castrelos/)).not.toBeInTheDocument()
  })

  it('announces new messages politely in a labelled log region', () => {
    renderPanel()

    const log = screen.getByRole('log', { name: 'Mensajes con Bea' })
    expect(log).toHaveAttribute('aria-live', 'polite')
  })

  it('inserts a day separator when the day changes', () => {
    const messages = [
      { id: 1, senderUsername: 'bea', content: 'hola', sentAt: '2020-01-01T10:00:00Z' },
      { id: 2, senderUsername: 'ana', content: 'que tal', sentAt: '2020-01-01T10:05:00Z' },
      { id: 3, senderUsername: 'bea', content: 'bien', sentAt: '2020-01-05T10:00:00Z' },
    ]
    renderPanel({ currentMessages: messages })

    expect(screen.getAllByRole('separator')).toHaveLength(2)
  })

  it('disables the send button without text or connection and is a round icon button', () => {
    const { rerender } = renderPanel({ draftMessage: '' })
    expect(screen.getByRole('button', { name: 'Enviar mensaje' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Enviar mensaje' })).toHaveClass('message-send-btn')

    rerender(
      <ChatPane
        selectedChat={{ id: 1, name: 'Bea', type: 'INDIVIDUAL' }}
        currentMessages={[]}
        currentUsername="ana"
        draftMessage="hola"
        onDraftChange={vi.fn()}
        onSendMessage={vi.fn()}
        onLeaveChat={vi.fn()}
        onOpenUserProfile={vi.fn()}
        onSelectedAvatarError={vi.fn()}
        websocketConnected
        />,
    )
    expect(screen.getByRole('button', { name: 'Enviar mensaje' })).toBeEnabled()
  })

  it("formats message times in the interface language and the viewer's time zone, not a fixed one (BUG-063, D-019, D-084)", () => {
    const spy = vi.spyOn(Intl, 'DateTimeFormat')
    renderPanel({ currentMessages: [{ id: 1, content: 'hola', senderUsername: 'bea', sentAt: '2026-10-23T13:30:00Z' }] })

    expect(spy).toHaveBeenCalled()
    for (const [locale, options] of spy.mock.calls) {
      expect(locale).toBe(intlLocale())
      expect(options).not.toHaveProperty('timeZone')
    }
    spy.mockRestore()
  })

  it('renders system messages of a group centered, composed from the payload (T12)', () => {
    renderPanel({
      selectedChat: { id: 1, name: 'Trail', type: 'GROUP' },
      currentMessages: [{
        id: 'm1', type: 'SYSTEM', content: 'respaldo', senderUsername: null, sentAt: '2026-10-27T10:00:00',
        systemPayload: { action: 'MEMBER_ADDED', actor: 'bea', targets: ['ana'] },
      }],
    })

    expect(screen.getByText('@bea te añadió al grupo')).toHaveClass('message-system')
    expect(screen.queryByText('respaldo')).not.toBeInTheDocument()
  })

  it('opens the group info from the header name, with the participants below and no fake status or info icon (T29q)', () => {
    const onOpenGroupInfo = vi.fn()
    renderPanel({
      selectedChat: { id: 1, name: 'Trail', type: 'GROUP' },
      onOpenGroupInfo,
      groupParticipants: { count: 7, names: ['Ana', 'Lucía', 'Marta'] },
    })

    expect(screen.getByText('Ana, Lucía, Marta y 4 más')).toBeInTheDocument()
    expect(screen.queryByText('Toca para ver el grupo')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Info del grupo' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByText('Trail'))

    expect(onOpenGroupInfo).toHaveBeenCalled()
  })

  it('shows @username instead of a fake "En linea" in private chats (T29q)', () => {
    renderPanel({ selectedChat: { id: 1, name: 'Bea Souto', username: 'bea', type: 'INDIVIDUAL' } })

    expect(screen.getByText('Bea Souto')).toBeInTheDocument()
    expect(screen.getByText('@bea')).toBeInTheDocument()
    expect(screen.queryByText('En linea')).not.toBeInTheDocument()
  })

  it('never repeats the title as subtitle when she has no name (T108)', () => {
    renderPanel({ selectedChat: { id: 1, name: 'bea', username: 'bea', type: 'INDIVIDUAL' } })

    expect(screen.getByText('bea')).toBeInTheDocument()
    expect(screen.queryByText('@bea', { selector: '.chat-status' })).not.toBeInTheDocument()
  })

  it('a quedada chat says its day under the name, and that line opens the quedada (T108)', () => {
    const onOpenEvent = vi.fn()
    const onOpenGroupInfo = vi.fn()
    const origin = { type: 'EVENT', id: '0190a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b', name: 'Cuestas en Castrelos', startsAt: `${new Date().getFullYear()}-12-22T08:30:00Z`, timezone: 'Europe/Madrid' }
    renderPanel({
      selectedChat: { id: 3, name: 'Cuestas en Castrelos', type: 'GROUP' },
      groupOrigin: origin,
      groupParticipants: { count: 1, names: ['Demo'] },
      onOpenEvent,
      onOpenGroupInfo,
    })

    const link = screen.getByRole('link', { name: /^Quedada · 22 \S+$/ })
    expect(link).toHaveAttribute('href', `/events/${origin.id}`)
    expect(screen.queryByText('Demo')).not.toBeInTheDocument()
    fireEvent.click(link)
    expect(onOpenEvent).toHaveBeenCalledWith(origin)
    expect(onOpenGroupInfo).not.toHaveBeenCalled()

    fireEvent.click(screen.getByRole('button', { name: 'Cuestas en Castrelos' }))
    expect(onOpenGroupInfo).toHaveBeenCalledTimes(1)
  })

  it('builds the group subtitle (T29q)', () => {
    expect(groupSubtitle(['Ana', 'Lucía', 'Marta'], 7)).toBe('Ana, Lucía, Marta y 4 más')
    expect(groupSubtitle(['Ana', 'Lucía'], 2)).toBe('Ana y Lucía')
    expect(groupSubtitle([], 7)).toBe('7 participantes')
    expect(groupSubtitle(null, 0)).toBe('')
  })

  it('sends with Enter on desktop but not with Shift+Enter (T29q)', () => {
    const onSendMessage = vi.fn()
    window.matchMedia = vi.fn().mockReturnValue({ matches: true })
    renderPanel({ draftMessage: 'hola', onSendMessage })
    const input = screen.getByLabelText('Mensaje')

    fireEvent.keyDown(input, { key: 'Enter', shiftKey: true })
    expect(onSendMessage).not.toHaveBeenCalled()
    fireEvent.keyDown(input, { key: 'Enter' })
    expect(onSendMessage).toHaveBeenCalledTimes(1)
    delete window.matchMedia
  })

  describe('author blocks in groups (T29q)', () => {
    const group = { id: 1, name: 'Trail', type: 'GROUP' }
    const msg = (id, user, time, extra = {}) => ({
      id, senderUsername: user, senderFullName: `${user} Pérez`, senderAvatarUrl: null,
      content: `m${id}`, sentAt: `2026-10-22T${time}`, ...extra,
    })

    it('shows one avatar and the username per block, without @, and opens the profile', () => {
      const onOpenAuthorProfile = vi.fn()
      renderPanel({
        selectedChat: group,
        onOpenAuthorProfile,
        currentMessages: [
          msg(1, 'bea', '10:00:00Z'),
          msg(2, 'bea', '10:02:00Z'),
          msg(3, 'bea', '10:08:00Z'), // 6 minutes later: new block
          msg(4, 'cris', '10:09:00Z'),
        ],
      })

      expect(screen.getAllByRole('button', { name: /Ver perfil de/ })).toHaveLength(3)
      expect(screen.getAllByText('bea')).toHaveLength(2)
      expect(screen.getAllByText('cris')).toHaveLength(1)
      expect(screen.queryByText('@bea')).not.toBeInTheDocument()
      expect(screen.queryByText('Propietaria')).not.toBeInTheDocument()
      expect(screen.getAllByRole('group', { name: 'bea Pérez' })).toHaveLength(2)
      fireEvent.click(screen.getAllByRole('button', { name: 'Ver perfil de cris Pérez' })[0])
      expect(onOpenAuthorProfile).toHaveBeenCalledWith('cris')
    })

    it('breaks the block at a system message and does not show avatars on my messages', () => {
      renderPanel({
        selectedChat: group,
        currentMessages: [
          msg(1, 'bea', '10:00:00Z'),
          { id: 2, type: 'SYSTEM', senderUsername: null, content: 'x', sentAt: '2026-10-22T10:01:00Z', systemPayload: { action: 'MEMBER_ADDED', actor: 'bea', targets: ['cris'] } },
          msg(3, 'bea', '10:02:00Z'),
          msg(4, 'ana', '10:03:00Z'),
        ],
      })

      expect(screen.getAllByRole('button', { name: 'Ver perfil de bea Pérez' })).toHaveLength(2)
      expect(screen.queryByRole('button', { name: 'Ver perfil de ana Pérez' })).not.toBeInTheDocument()
      expect(screen.queryByText('ana')).not.toBeInTheDocument()
    })

    it('shows no avatars in private chats', () => {
      renderPanel({ currentMessages: [msg(1, 'bea', '10:00:00Z')] })

      expect(screen.queryByRole('button', { name: /Ver perfil de/ })).not.toBeInTheDocument()
      expect(screen.queryByText('bea')).not.toBeInTheDocument()
    })
  })

  describe('messages of someone she blocked (BUG-148, D-022.6)', () => {
    const group = { id: 1, name: 'Trail', type: 'GROUP' }
    const msg = (id, user, time, extra = {}) => ({
      id, senderUsername: user, senderFullName: `${user} Pérez`, senderAvatarUrl: null,
      content: `m${id}`, sentAt: `2026-10-22T${time}`, ...extra,
    })

    it('folds them in a group, without name, avatar nor text, until she taps Ver', () => {
      renderPanel({
        selectedChat: group,
        currentMessages: [
          msg(1, 'bea', '10:00:00Z', { blockedByMe: true }),
          msg(2, 'bea', '10:01:00Z', { blockedByMe: true }),
          msg(3, 'cris', '10:02:00Z'),
        ],
      })

      expect(screen.getAllByText(/Mensaje de una usuaria bloqueada/)).toHaveLength(2)
      expect(screen.queryByText('m1')).not.toBeInTheDocument()
      expect(screen.queryByText('m2')).not.toBeInTheDocument()
      expect(screen.queryByText('bea')).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Ver perfil de bea Pérez' })).not.toBeInTheDocument()
      expect(screen.getByText('m3')).toBeInTheDocument()

      fireEvent.click(screen.getAllByRole('button', { name: 'Ver' })[1])

      // Only that message unfolds, as a block of its own with its author
      expect(screen.getByText('m2')).toBeInTheDocument()
      expect(screen.queryByText('m1')).not.toBeInTheDocument()
      expect(screen.getAllByText(/Mensaje de una usuaria bloqueada/)).toHaveLength(1)
      expect(screen.getByRole('button', { name: 'Ver perfil de bea Pérez' })).toBeInTheDocument()
      expect(screen.getByText('bea')).toBeInTheDocument()
    })

    it('does not fold what is only marked for the banner (a muted chat, T55b)', () => {
      renderPanel({ selectedChat: group, currentMessages: [msg(1, 'bea', '10:00:00Z', { mutedForMe: true })] })

      expect(screen.queryByText(/Mensaje de una usuaria bloqueada/)).not.toBeInTheDocument()
      expect(screen.getByText('m1')).toBeInTheDocument()
    })

    it('has no menu on a folded message', () => {
      renderPanel({ selectedChat: group, currentMessages: [msg(1, 'bea', '10:00:00Z', { blockedByMe: true })] })

      expect(screen.queryByRole('button', { name: /m1/ })).not.toBeInTheDocument()
      expect(document.querySelector('.message--pressable')).toBeNull()
    })

    it('folds neither her own messages, nor system or deleted ones, nor anything in a private chat', () => {
      const { unmount } = renderPanel({
        selectedChat: group,
        currentMessages: [
          msg(1, 'ana', '10:00:00Z', { blockedByMe: true }),
          { id: 2, type: 'SYSTEM', senderUsername: null, content: 'x', sentAt: '2026-10-22T10:01:00Z', blockedByMe: true, systemPayload: { action: 'MEMBER_ADDED', actor: 'bea', targets: ['cris'] } },
          msg(3, 'bea', '10:02:00Z', { blockedByMe: true, deleted: true }),
        ],
      })
      expect(screen.queryByText(/Mensaje de una usuaria bloqueada/)).not.toBeInTheDocument()
      expect(screen.getByText('m1')).toBeInTheDocument()
      unmount()

      renderPanel({ currentMessages: [msg(4, 'bea', '10:03:00Z', { blockedByMe: true })] })
      expect(screen.queryByText(/Mensaje de una usuaria bloqueada/)).not.toBeInTheDocument()
      expect(screen.getByText('m4')).toBeInTheDocument()
    })
  })

  describe('message menu (T29ac) and deletion (T20d, T29ad)', () => {
    const messages = [
      { id: 'm1', senderUsername: 'bea', content: 'hola', sentAt: '2026-10-22T10:00:00Z' },
      { id: 'm2', senderUsername: 'cris', content: '', deleted: true, deletedReason: 'MODERATION', sentAt: '2026-10-22T10:01:00Z' },
      { id: 'm3', senderUsername: 'ana', content: 'mío', sentAt: '2026-10-22T10:02:00Z' },
    ]
    const group = { id: 1, name: 'Comunidad', type: 'GROUP' }
    const items = () => screen.getAllByRole('menuitem').map((item) => item.textContent)

    afterEach(() => vi.useRealTimers())

    it('has no delete button next to the messages any more', () => {
      renderPanel({ selectedChat: group, currentMessages: messages, moderationRole: 'OWNER', onDeleteMessage: vi.fn() })

      expect(screen.queryByRole('button', { name: /Eliminar mensaje/ })).not.toBeInTheDocument()
    })

    it('opens the menu after a long press, not on a short tap or a scroll', () => {
      vi.useFakeTimers()
      renderPanel({ selectedChat: group, currentMessages: messages, onDeleteMessage: vi.fn(), onOpenAuthorProfile: vi.fn() })
      const bubble = screen.getByText('hola')

      fireEvent.pointerDown(bubble, { button: 0, clientX: 50, clientY: 50 })
      act(() => vi.advanceTimersByTime(200))
      fireEvent.pointerUp(bubble)
      act(() => vi.advanceTimersByTime(500))
      expect(screen.queryByRole('menu')).not.toBeInTheDocument()

      fireEvent.pointerDown(bubble, { button: 0, clientX: 50, clientY: 50 })
      fireEvent.pointerMove(bubble, { clientX: 50, clientY: 90 })
      act(() => vi.advanceTimersByTime(600))
      expect(screen.queryByRole('menu')).not.toBeInTheDocument()

      fireEvent.pointerDown(bubble, { button: 0, clientX: 50, clientY: 50 })
      act(() => vi.advanceTimersByTime(500))
      expect(screen.getByRole('menu', { name: 'Opciones del mensaje' })).toBeInTheDocument()
    })

    it('highlights the message whose menu is open and dims the chat, and goes back when it closes (T29ar)', () => {
      renderPanel({ selectedChat: group, currentMessages: messages, onDeleteMessage: vi.fn(), onOpenAuthorProfile: vi.fn() })
      const log = screen.getByRole('log')
      expect(log.className).not.toContain('messages--menu-open')

      fireEvent.contextMenu(screen.getByText('hola'))
      expect(screen.getByText('hola').closest('.message').className).toContain('message--active')
      expect(screen.getByText('mío').closest('.message').className).not.toContain('message--active')
      expect(log.className).toContain('messages--menu-open')

      fireEvent.keyDown(document, { key: 'Escape' })
      expect(screen.getByText('hola').closest('.message').className).not.toContain('message--active')
      expect(log.className).not.toContain('messages--menu-open')
    })

    it('opens with right click or Enter and offers copy and profile on a message of another', () => {
      const onOpenAuthorProfile = vi.fn()
      renderPanel({ selectedChat: group, currentMessages: messages, onDeleteMessage: vi.fn(), onOpenAuthorProfile })

      fireEvent.contextMenu(screen.getByText('hola'))
      expect(items()).toEqual(['Copiar texto', 'Ver perfil'])
      fireEvent.click(screen.getByRole('menuitem', { name: 'Ver perfil' }))
      expect(onOpenAuthorProfile).toHaveBeenCalledWith('bea')
      expect(screen.queryByRole('menu')).not.toBeInTheDocument()

      fireEvent.keyDown(screen.getByText('hola'), { key: 'Enter' })
      expect(screen.getByRole('menu')).toBeInTheDocument()
    })

    it('offers Denunciar on a message of another, but not on mine or on a system one (T68)', () => {
      const onReportMessage = vi.fn()
      const system = { id: 'm4', type: 'SYSTEM', senderUsername: null, content: 'x', sentAt: '2026-10-22T10:03:00Z', systemPayload: { action: 'MEMBER_ADDED', actor: 'bea', targets: ['cris'] } }
      renderPanel({ selectedChat: group, currentMessages: [...messages, system], onReportMessage })

      fireEvent.contextMenu(screen.getByText('mío'))
      expect(items()).not.toContain('Denunciar')
      fireEvent.click(screen.getByRole('menuitem', { name: 'Copiar texto' }))

      fireEvent.contextMenu(screen.getByText('hola'))
      expect(items()).toEqual(['Copiar texto', 'Denunciar'])
      fireEvent.click(screen.getByRole('menuitem', { name: 'Denunciar' }))
      expect(onReportMessage).toHaveBeenCalledWith(messages[0])
      expect(screen.queryByRole('menu')).not.toBeInTheDocument()
    })

    it('offers no Ver perfil in a private chat: the header opens it', () => {
      renderPanel({ currentMessages: [messages[0]], onOpenAuthorProfile: vi.fn() })

      fireEvent.contextMenu(screen.getByText('hola'))
      expect(items()).toEqual(['Copiar texto'])
    })

    it('lets the author delete her own message without being moderation (D-030)', () => {
      const onDeleteMessage = vi.fn()
      renderPanel({ selectedChat: group, currentMessages: messages, onDeleteMessage, onOpenAuthorProfile: vi.fn() })

      fireEvent.contextMenu(screen.getByText('mío'))
      expect(items()).toEqual(['Copiar texto', 'Eliminar'])
      fireEvent.click(screen.getByRole('menuitem', { name: 'Eliminar' }))

      expect(onDeleteMessage).toHaveBeenCalledWith(messages[2])
    })

    it('offers Eliminar on others only where the server would allow it (T20e)', () => {
      const staff = [
        { id: 'm1', senderUsername: 'bea', content: 'hola', authorRole: 'OWNER', sentAt: '2026-10-22T10:00:00Z' },
        { id: 'm2', senderUsername: 'cris', content: 'ey', authorRole: 'MODERATOR', sentAt: '2026-10-22T10:01:00Z' },
        { id: 'm3', senderUsername: 'dani', content: 'buenas', sentAt: '2026-10-22T10:02:00Z' },
      ]
      renderPanel({ selectedChat: group, currentMessages: staff, moderationRole: 'MODERATOR', onDeleteMessage: vi.fn() })
      const offersDelete = (text) => {
        fireEvent.contextMenu(screen.getByText(text))
        const offered = screen.queryByRole('menuitem', { name: 'Eliminar' }) !== null
        fireEvent.keyDown(document, { key: 'Escape' })
        return offered
      }

      expect(screen.queryByText('Propietaria')).not.toBeInTheDocument()
      expect(offersDelete('hola')).toBe(false)
      expect(offersDelete('ey')).toBe(false)
      expect(offersDelete('buenas')).toBe(true)
    })

    it('copies the text and says so', async () => {
      const writeText = vi.fn().mockResolvedValue(undefined)
      Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true })
      renderPanel({ selectedChat: group, currentMessages: messages })

      fireEvent.contextMenu(screen.getByText('hola'))
      fireEvent.click(screen.getByRole('menuitem', { name: 'Copiar texto' }))

      expect(writeText).toHaveBeenCalledWith('hola')
      expect(await screen.findByText('Texto copiado')).toBeInTheDocument()
    })

    it('closes the menu when its message is deleted meanwhile', () => {
      const { rerender } = renderPanel({ selectedChat: group, currentMessages: messages })
      fireEvent.contextMenu(screen.getByText('hola'))
      expect(screen.getByRole('menu')).toBeInTheDocument()

      rerender(
        <ChatPane
          selectedChat={group}
          currentMessages={[{ ...messages[0], deleted: true, content: '', deletedReason: 'AUTHOR' }]}
          currentUsername="ana"
          draftMessage=""
          onDraftChange={vi.fn()}
          onSendMessage={vi.fn()}
          onLeaveChat={vi.fn()}
          onOpenUserProfile={vi.fn()}
          onSelectedAvatarError={vi.fn()}
          websocketConnected
            />,
      )
      expect(screen.queryByRole('menu')).not.toBeInTheDocument()
      expect(screen.getByText('Mensaje eliminado')).toBeInTheDocument()
    })

    it('tells a deletion by moderation from one by the author', () => {
      renderPanel({ selectedChat: group, currentMessages: messages })

      expect(screen.getByText('Mensaje eliminado por moderación')).toBeInTheDocument()
    })
  })

  describe('older history (BUG-053)', () => {
    const observers = []
    beforeEach(() => {
      observers.length = 0
      globalThis.IntersectionObserver = class {
        constructor(cb) { this.cb = cb; observers.push(this) }
        observe() { this.cb([{ isIntersecting: true }]) }
        disconnect() {}
      }
    })
    afterEach(() => { delete globalThis.IntersectionObserver })

    it('does not auto-load again after a failure and offers a manual retry', () => {
      const onLoadOlder = vi.fn()
      renderPanel({ hasMoreHistory: true, olderError: true, onLoadOlder })

      expect(onLoadOlder).not.toHaveBeenCalled()
      expect(screen.getByRole('alert')).toHaveTextContent('No se pudieron cargar los mensajes anteriores')
      fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
      expect(onLoadOlder).toHaveBeenCalledTimes(1)
    })

    it('does not recreate the observer when only the callback identity changes', () => {
      const { rerender } = renderPanel({ hasMoreHistory: true, onLoadOlder: vi.fn() })
      const created = observers.length
      rerender(
        <ChatPane
          selectedChat={{ id: 1, name: 'Bea', type: 'INDIVIDUAL' }}
          currentMessages={[]}
          currentUsername="ana"
          draftMessage="h"
          onDraftChange={vi.fn()}
          onSendMessage={vi.fn()}
          onLeaveChat={vi.fn()}
          onOpenUserProfile={vi.fn()}
          onSelectedAvatarError={vi.fn()}
          websocketConnected
              hasMoreHistory
          onLoadOlder={vi.fn()}
        />,
      )
      expect(observers.length).toBe(created)
    })
  })

  it('without permission to write shows who writes instead of the composer (T37)', () => {
    renderPanel({ canWrite: false, lockedText: 'Solo la moderación puede escribir en este chat' })

    expect(screen.getByRole('status')).toHaveTextContent('Solo la moderación puede escribir en este chat')
    expect(screen.queryByLabelText('Mensaje')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Enviar mensaje' })).not.toBeInTheDocument()
  })

  describe('scroll on new messages (BUG-059)', () => {
    const msg = (id, sender, at = '2026-10-23T10:00:00Z') => ({ id, senderUsername: sender, content: `m${id}`, sentAt: at })

    // jsdom has no layout: describe a 1000px list scrolled to `top`
    const scrolledTo = (log, top) => {
      Object.defineProperty(log, 'scrollHeight', { configurable: true, value: 1000 })
      Object.defineProperty(log, 'clientHeight', { configurable: true, value: 400 })
      log.scrollTop = top
      fireEvent.scroll(log)
    }
    const rerenderWith = (view, messages) => view.rerender(
      <ChatPane
        selectedChat={{ id: 1, name: 'Bea', type: 'INDIVIDUAL' }}
        currentMessages={messages}
        currentUsername="ana"
        draftMessage=""
        onDraftChange={vi.fn()}
        onSendMessage={vi.fn()}
        onLeaveChat={vi.fn()}
        onOpenUserProfile={vi.fn()}
        onSelectedAvatarError={vi.fn()}
        websocketConnected
      />,
    )

    it('keeps her position and offers "Mensajes nuevos" when she is reading older messages', () => {
      const view = renderPanel({ currentMessages: [msg(1, 'bea'), msg(2, 'bea')] })
      const log = screen.getByRole('log')
      scrolledTo(log, 100)

      rerenderWith(view, [msg(1, 'bea'), msg(2, 'bea'), msg(3, 'bea')])

      expect(log.scrollTop).toBe(100)
      fireEvent.click(screen.getByRole('button', { name: 'Mensajes nuevos' }))
      expect(log.scrollTop).toBe(1000)
      expect(screen.queryByRole('button', { name: 'Mensajes nuevos' })).not.toBeInTheDocument()
    })

    it('follows new messages when she is at the end', () => {
      const view = renderPanel({ currentMessages: [msg(1, 'bea')] })
      const log = screen.getByRole('log')
      scrolledTo(log, 570)

      rerenderWith(view, [msg(1, 'bea'), msg(2, 'bea')])

      expect(log.scrollTop).toBe(1000)
      expect(screen.queryByRole('button', { name: 'Mensajes nuevos' })).not.toBeInTheDocument()
    })

    it('goes to the end for her own message even when she was reading older ones', () => {
      const view = renderPanel({ currentMessages: [msg(1, 'bea')] })
      const log = screen.getByRole('log')
      scrolledTo(log, 0)

      rerenderWith(view, [msg(1, 'bea'), msg(2, 'ana')])

      expect(log.scrollTop).toBe(1000)
    })
  })

  describe('keyboard on mobile (BUG-147)', () => {
    const msg = (id, sender) => ({ id, senderUsername: sender, content: `m${id}`, sentAt: '2026-10-23T10:00:00Z' })
    let resize
    beforeEach(() => {
      vi.stubGlobal('ResizeObserver', class {
        constructor(callback) { resize = callback }
        observe() {}
        disconnect() {}
      })
    })
    afterEach(() => vi.unstubAllGlobals())

    const layout = (log, { height, top }) => {
      Object.defineProperty(log, 'scrollHeight', { configurable: true, value: 1000 })
      Object.defineProperty(log, 'clientHeight', { configurable: true, value: height })
      log.scrollTop = top
    }

    it('keeps the newest messages in sight when the keyboard shrinks the list', () => {
      renderPanel({ currentMessages: [msg(1, 'bea'), msg(2, 'bea')] })
      const log = screen.getByRole('log')
      layout(log, { height: 600, top: 400 })
      fireEvent.scroll(log)

      layout(log, { height: 300, top: 400 })
      act(() => resize())

      expect(log.scrollTop).toBe(1000)
    })

    it('leaves her place alone when she was reading older messages', () => {
      renderPanel({ currentMessages: [msg(1, 'bea'), msg(2, 'bea')] })
      const log = screen.getByRole('log')
      layout(log, { height: 600, top: 0 })
      fireEvent.scroll(log)

      layout(log, { height: 300, top: 0 })
      act(() => resize())

      expect(log.scrollTop).toBe(0)
    })

    it('sending does not take the focus from the field, so the keyboard stays open', () => {
      const onSendMessage = vi.fn()
      renderPanel({ draftMessage: 'hola', onSendMessage })
      const field = screen.getByRole('textbox', { name: 'Mensaje' })
      field.focus()
      const send = screen.getByRole('button', { name: 'Enviar mensaje' })

      expect(fireEvent.pointerDown(send)).toBe(false)
      expect(fireEvent.mouseDown(send)).toBe(false)
      fireEvent.click(send)

      expect(onSendMessage).toHaveBeenCalledTimes(1)
      expect(document.activeElement).toBe(field)
    })
  })

  describe('times (T54, D-047)', () => {
    const at = (id, sender, time, day = '2026-11-20') => ({ id, senderUsername: sender, content: `m${id}`, sentAt: `${day}T${time}Z` })
    const timeOf = (text) => screen.getByText(text).closest('.message').querySelector('time')

    it('puts the time only in the last bubble of each run, never in a separator', () => {
      renderPanel({
        currentMessages: [
          at(1, 'bea', '10:00:00'),
          at(2, 'bea', '10:02:00'),
          at(3, 'ana', '10:03:00'), // another author: new run
          at(4, 'ana', '10:20:00'), // 17 minutes later: new run
          at(5, 'ana', '10:21:00'),
        ],
      })
      expect(timeOf('m1')).toBeNull()
      expect(timeOf('m2')).not.toBeNull()
      expect(timeOf('m3')).not.toBeNull()
      expect(timeOf('m4')).toBeNull()
      expect(timeOf('m5')).toHaveAttribute('dateTime', '2026-11-20T10:21:00Z')
      expect(document.querySelector('.message-time-marker')).toBeNull()
    })

    it('the day separator shows only the day', () => {
      renderPanel({ currentMessages: [at(1, 'bea', '12:00:00', '2026-11-18'), at(2, 'bea', '12:00:00', '2026-11-19')] })
      expect(timeOf('m1')).not.toBeNull()
      expect(timeOf('m2')).not.toBeNull()
      for (const separator of screen.getAllByRole('separator')) {
        expect(separator.textContent).not.toMatch(/\d{1,2}:\d{2}/)
      }
    })
  })
})

