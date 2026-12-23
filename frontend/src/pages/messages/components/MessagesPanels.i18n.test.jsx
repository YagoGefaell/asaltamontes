import { render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import i18n from '../../../i18n/index.js'
import ConversationsPane from './ConversationsPanel.jsx'
import ChatPane from './ChatPanel.jsx'
import { systemMessageText } from '../../../features/messages/utils/systemMessage.js'
import { groupSubtitle } from '../../../features/messages/utils/groupSubtitle.js'

// T131: the chat list, a chat and its system messages in English (the rest of the tests read the Spanish texts)
describe('Messages in English', () => {
  it('the list says what there is, with its counts in the plural', () => {
    i18n.changeLanguage('en')
    const chat = { id: 'c1', type: 'INDIVIDUAL', name: 'Ana', username: 'ana', lastMsg: 'Hi', unreadCount: 1 }
    render(
      <ConversationsPane chats={[chat]} requestCount={2} onOpenRequests={vi.fn()} onEnterChat={vi.fn()} onAvatarError={vi.fn()}
        formatMessageTime={() => ''} onCreateGroup={vi.fn()} onBack={vi.fn()} />,
    )
    expect(screen.getByRole('heading', { name: 'Messages' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Create group' })).toBeInTheDocument()
    expect(screen.getByText('Requests')).toBeInTheDocument()
    expect(screen.getByRole('img', { name: '2 requests' })).toBeInTheDocument()
    expect(screen.getByRole('img', { name: '1 unread message' })).toBeInTheDocument()
  })

  it('an empty chat invites her to write, and a request shows its actions', () => {
    i18n.changeLanguage('en')
    const requestActions = { onAccept: vi.fn(), onDelete: vi.fn(), onBlock: vi.fn(), onReport: vi.fn(), busy: false }
    render(
      <ChatPane selectedChat={{ id: 'c1', type: 'INDIVIDUAL', name: 'Ana', username: 'ana' }} currentMessages={[]} currentUsername="me"
        draftMessage="" onDraftChange={vi.fn()} onSendMessage={vi.fn()} onLeaveChat={vi.fn()} onOpenUserProfile={vi.fn()}
        requestActions={requestActions} websocketConnected={false} websocketStatus="reconnecting" />,
    )
    expect(screen.getByText('Start the conversation with @ana')).toBeInTheDocument()
    expect(screen.getByText('Reconnecting…')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Accept' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Delete' })).toBeInTheDocument()
  })

  it('system messages and the group subtitle', () => {
    i18n.changeLanguage('en')
    const added = { systemPayload: { action: 'MEMBER_ADDED', actor: 'lucia', targets: ['me', 'marta'] } }
    expect(systemMessageText(added, 'me')).toBe('@lucia added you and @marta')
    expect(systemMessageText({ systemPayload: { action: 'MEMBER_LEFT', actor: 'me' } }, 'me')).toBe('You left the group')
    expect(groupSubtitle(['Ana', 'Lucía', 'Marta'], 7)).toBe('Ana, Lucía, Marta and 4 more')
    expect(groupSubtitle([], 1)).toBe('1 participant')
  })
})
