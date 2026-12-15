import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { MemoryRouter } from 'react-router-dom'
import ConversationsPane from './ConversationsPanel.jsx'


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
      inbox="PRIVATE"
      {...props}
    />,
  )
}

describe('ConversationsPanel', () => {
  it('«Quedadas · Privados» (T67): two tabs with their unread chats, and the choice goes up', () => {
    const onInboxChange = vi.fn()
    renderPane({ inbox: 'PRIVATE', onInboxChange, unreadByInbox: { EVENTS: 3, PRIVATE: 0 } })

    const events = screen.getByRole('tab', { name: 'Quedadas, 3 sin leer' })
    expect(events).toHaveTextContent('Quedadas3')
    expect(events).toHaveAttribute('aria-selected', 'false')
    expect(screen.getByRole('tab', { name: 'Privados' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByRole('tabpanel')).toHaveAttribute('aria-labelledby', 'inbox-tab-PRIVATE')
    fireEvent.click(events)
    expect(onInboxChange).toHaveBeenCalledWith('EVENTS')
  })

  it('an empty «Quedadas» points to the quedadas (T67)', () => {
    render(
      <MemoryRouter>
        <ConversationsPane loadingChats={false} errorChats={null} chats={[]} inbox="EVENTS" onEnterChat={vi.fn()}
          onAvatarError={vi.fn()} formatMessageTime={() => '10:00'} onCreateGroup={vi.fn()} creatingGroup={false} />
      </MemoryRouter>,
    )

    expect(screen.getByText(/No tienes chats de quedadas activas\./)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Busca una quedada' })).toHaveAttribute('href', '/events')
  })

  it('with no conversations, one line whose link creates a group (T86b)', () => {
    const onCreateGroup = vi.fn()
    renderPane({ onCreateGroup })

    expect(screen.getByText(/Aún no tienes conversaciones\./)).toHaveTextContent('Aún no tienes conversaciones. Crea un grupo')
    fireEvent.click(screen.getByRole('button', { name: 'Crea un grupo' }))
    expect(onCreateGroup).toHaveBeenCalledTimes(1)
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

  it('a muted chat shows the crossed bell and its unread count in grey (T55c, D-049); a tap opens it', () => {
    const onEnterChat = vi.fn()
    renderPane({
      onEnterChat,
      chats: [{ id: 'c1', name: 'Bea', type: 'INDIVIDUAL', unreadCount: 3, lastMsg: 'hola', mute: { muted: true, forever: true, mutedUntil: null } }],
    })
    expect(screen.getByRole('img', { name: 'Silenciado' })).toBeInTheDocument()
    expect(screen.getByRole('img', { name: '3 mensajes sin leer' })).toHaveClass('unread-count--muted')
    fireEvent.click(screen.getByRole('button', { name: /Bea/ }))
    expect(onEnterChat).toHaveBeenCalled()
  })
})
