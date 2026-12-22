import { useContext, useEffect } from 'react'
import { act, render, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const listener = vi.hoisted(() => ({ onMessage: null, onRemoved: null, onDeleted: null, onRequest: null, onAccepted: null }))
const auth = vi.hoisted(() => ({ isAuthenticated: true, sendMessage: () => {} }))

vi.mock('../../auth/hooks/useAuth', () => ({
  useAuth: () => ({
    websocketClient: null,
    websocketConnected: false,
    isAuthenticated: auth.isAuthenticated,
    sendMessage: auth.sendMessage,
    currentUser: { username: 'ana' },
  }),
}))
vi.mock('../hooks/useGlobalMessageListener', () => ({
  useGlobalMessageListener: (_client, _connected, onMessage, _onError, onRemoved, onDeleted, onRequest, onAccepted) => {
    listener.onRequest = onRequest
    listener.onAccepted = onAccepted
    listener.onMessage = onMessage
    listener.onRemoved = onRemoved
    listener.onDeleted = onDeleted
  },
}))
vi.mock('../services/messages.service.js', () => ({
  getMyConversationsRequest: vi.fn().mockResolvedValue({ items: [], hasMore: false }),
  getConversationMessagesRequest: vi.fn(),
  getMessagesAfterRequest: vi.fn().mockResolvedValue([]),
  markConversationReadRequest: vi.fn().mockResolvedValue(undefined),
  getPrivateConversationRequest: vi.fn(),
  createPrivateConversationRequest: vi.fn(),
  createGroupConversationRequest: vi.fn(),
  getMessageRequestsRequest: vi.fn().mockResolvedValue({ items: [], hasMore: false, nextBefore: null }),
  getMessageRequestCountRequest: vi.fn().mockResolvedValue(0),
  acceptMessageRequestRequest: vi.fn().mockResolvedValue(undefined),
  deleteMessageRequestRequest: vi.fn().mockResolvedValue(undefined),
}))

import { ConversationsProvider } from './conversations.provider.jsx'
import { dismissMessageBanner, getMessageBanner } from '../utils/messageBanner.js'
import { ConversationsContext } from '../hooks/conversations.context'
import { acceptMessageRequestRequest, createGroupConversationRequest, createPrivateConversationRequest, deleteMessageRequestRequest, getConversationMessagesRequest, getMessageRequestCountRequest, getMessageRequestsRequest, getMyConversationsRequest, getPrivateConversationRequest, markConversationReadRequest } from '../services/messages.service.js'

function renderProvider() {
  auth.isAuthenticated = true
  auth.sendMessage = vi.fn()
  const ctx = { current: null }
  const Probe = () => {
    const value = useContext(ConversationsContext)
    useEffect(() => {
      ctx.current = value
    })
    return null
  }
  const tree = <ConversationsProvider><Probe /></ConversationsProvider>
  const utils = render(tree)
  ctx.rerender = () => utils.rerender(<ConversationsProvider><Probe /></ConversationsProvider>)
  return ctx
}

describe('ConversationsProvider history loading (BUG-051)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    listener.onMessage = null
  })

  it('still loads the history of a chat that only received a live message', async () => {
    getConversationMessagesRequest.mockResolvedValue({
      items: [{ id: 1, content: 'antiguo', senderUsername: 'bea', sentAt: '2026-10-22T10:00:00Z' }],
      hasMore: true,
      nextBefore: 'tok_1',
    })
    const ctx = renderProvider()
    await waitFor(() => expect(listener.onMessage).toBeTypeOf('function'))

    act(() => {
      listener.onMessage({ id: 2, conversationId: 7, content: 'nuevo', senderUsername: 'bea', sentAt: '2026-10-22T10:05:00Z' })
    })
    await act(async () => {
      await ctx.current.loadConversationMessages(7)
    })

    expect(getConversationMessagesRequest).toHaveBeenCalledWith(7)
    expect(ctx.current.chatMessages[7].map((m) => m.id)).toEqual([1, 2])
    expect(ctx.current.historyPaging[7].hasMore).toBe(true)
  })

  it('does not reload a chat whose first page is already loaded', async () => {
    getConversationMessagesRequest.mockResolvedValue({ items: [{ id: 1, content: 'a', senderUsername: 'bea', sentAt: '2026-10-22T10:00:00Z' }], hasMore: false, nextBefore: null })
    const ctx = renderProvider()
    await act(async () => {
      await ctx.current.loadConversationMessages(7)
    })
    await act(async () => {
      await ctx.current.loadConversationMessages(7)
    })

    expect(getConversationMessagesRequest).toHaveBeenCalledTimes(1)
  })
})

describe('ConversationsProvider older history failure (BUG-053)', () => {
  it('flags the error when loading older messages fails and clears it on retry', async () => {
    vi.clearAllMocks()
    getConversationMessagesRequest.mockResolvedValueOnce({ items: [{ id: 1, content: 'a', senderUsername: 'bea', sentAt: '2026-10-22T10:00:00Z' }], hasMore: true, nextBefore: 'tok_1' })
    const ctx = renderProvider()
    await act(async () => { await ctx.current.loadConversationMessages(7) })

    getConversationMessagesRequest.mockRejectedValueOnce(new Error('offline'))
    await act(async () => { await ctx.current.loadOlderMessages(7) })
    expect(ctx.current.historyPaging[7]).toMatchObject({ hasMore: true, loading: false, error: true })

    getConversationMessagesRequest.mockResolvedValueOnce({ items: [], hasMore: false, nextBefore: null })
    await act(async () => { await ctx.current.loadOlderMessages(7) })
    expect(ctx.current.historyPaging[7].error).toBeFalsy()
    expect(ctx.current.historyPaging[7].hasMore).toBe(false)
  })
})

describe('ConversationsProvider active chat (BUG-052)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    listener.onMessage = null
  })

  const live = { id: 2, conversationId: 7, content: 'nuevo', senderUsername: 'bea', sentAt: '2026-10-22T10:05:00Z' }

  it('counts a live message as unread once the active chat is cleared', async () => {
    const ctx = renderProvider()
    await waitFor(() => expect(listener.onMessage).toBeTypeOf('function'))
    act(() => {
      ctx.current.setChats([{ id: 7, type: 'INDIVIDUAL', name: 'Bea', unreadCount: 0 }])
      ctx.current.setActiveChatId(7)
    })
    act(() => listener.onMessage(live))
    expect(ctx.current.chats[0].unreadCount).toBe(0)
    expect(markConversationReadRequest).toHaveBeenCalledWith(7)

    markConversationReadRequest.mockClear()
    act(() => ctx.current.setActiveChatId(null))
    act(() => listener.onMessage({ ...live, id: 3 }))

    expect(ctx.current.chats[0].unreadCount).toBe(1)
    expect(markConversationReadRequest).not.toHaveBeenCalled()
  })

  it('does not count my own message, echoed from another device, as unread (BUG-060)', async () => {
    const ctx = renderProvider()
    await waitFor(() => expect(listener.onMessage).toBeTypeOf('function'))
    act(() => {
      ctx.current.setChats([{ id: 7, type: 'INDIVIDUAL', name: 'Bea', unreadCount: 0 }])
    })
    act(() => listener.onMessage({ ...live, id: 4, senderUsername: 'ana' }))

    expect(ctx.current.chats[0].unreadCount).toBe(0)
    expect(ctx.current.chats[0].lastMessageAt).toBe(live.sentAt)

    act(() => listener.onMessage({ ...live, id: 5 }))
    expect(ctx.current.chats[0].unreadCount).toBe(1)
  })

  it('clears the active chat on logout', async () => {
    const ctx = renderProvider()
    await waitFor(() => expect(ctx.current).not.toBeNull())
    act(() => ctx.current.setActiveChatId(7))
    expect(ctx.current.activeChatId).toBe(7)

    auth.isAuthenticated = false
    act(() => ctx.rerender())

    expect(ctx.current.activeChatId).toBeNull()
  })
})

describe('ConversationsProvider history failure (BUG-061)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    listener.onMessage = null
  })

  it('flags the error and does not mark the chat as read when the history fails, then recovers on retry', async () => {
    getConversationMessagesRequest.mockRejectedValueOnce(new Error('boom'))
    const ctx = renderProvider()
    await waitFor(() => expect(ctx.current).not.toBeNull())
    act(() => {
      ctx.current.setChats([{ id: 7, type: 'INDIVIDUAL', name: 'Bea', unreadCount: 3 }])
      ctx.current.setActiveChatId(7)
    })

    await act(async () => {
      await ctx.current.loadConversationMessages(7)
    })

    expect(ctx.current.historyError[7]).toBe(true)
    expect(ctx.current.historyPaging[7]).toBeUndefined()
    expect(ctx.current.chats.find((c) => c.id === 7).unreadCount).toBe(3)
    expect(markConversationReadRequest).not.toHaveBeenCalled()

    getConversationMessagesRequest.mockResolvedValueOnce({
      items: [{ id: 1, content: 'hola', senderUsername: 'bea', sentAt: '2026-10-22T10:00:00Z' }],
      hasMore: false,
      nextBefore: null,
    })
    await act(async () => {
      await ctx.current.loadConversationMessages(7)
    })

    expect(ctx.current.historyError[7]).toBe(false)
    expect(ctx.current.historyPaging[7]).toBeDefined()
    expect(ctx.current.chats.find((c) => c.id === 7).unreadCount).toBe(0)
  })
})

describe('ConversationsProvider chat list cursor (T30c)', () => {
  beforeEach(() => vi.clearAllMocks())

  it('asks for the next page of chats with the opaque nextBefore token it was given', async () => {
    const chat = (id) => ({ conversationId: id, displayName: 'x', type: 'INDIVIDUAL', unreadCount: 0, lastMessageAt: null })
    getMyConversationsRequest
      .mockResolvedValueOnce({ items: [chat('a')], hasMore: true, nextBefore: 'tok_page2', unreadChats: 0 })
      .mockResolvedValueOnce({ items: [chat('b')], hasMore: false, nextBefore: null, unreadChats: 0 })
    const ctx = renderProvider()
    await waitFor(() => expect(ctx.current?.chatsPaging?.nextBefore).toBe('tok_page2'))

    await act(async () => {
      await ctx.current.loadMoreChats()
    })

    expect(getMyConversationsRequest).toHaveBeenLastCalledWith({ before: 'tok_page2' })
  })
})

describe('ConversationsProvider archived chats (T65c)', () => {
  beforeEach(() => vi.clearAllMocks())

  it('opens an archived chat without adding it to the chat list, and adds any other', async () => {
    const ctx = renderProvider()
    await waitFor(() => expect(getMyConversationsRequest).toHaveBeenCalled())

    let archived
    act(() => {
      archived = ctx.current.upsertConversation({ conversationId: 'arch', type: 'GROUP', displayName: 'Cabras', archived: true })
    })
    expect(archived).toEqual(expect.objectContaining({ id: 'arch' }))
    expect(ctx.current.chats).toEqual([])

    act(() => {
      ctx.current.upsertConversation({ conversationId: 'live', type: 'GROUP', displayName: 'Grupo' })
    })
    await waitFor(() => expect(ctx.current.chats.map((chat) => chat.id)).toEqual(['live']))
  })
})

describe('ConversationsProvider group events (T12)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    listener.onMessage = null
  })

  it('drops a chat the user was removed from and reports it', async () => {
    getMyConversationsRequest.mockResolvedValue({
      items: [{ conversationId: 'g1', displayName: 'Trail', type: 'GROUP', unreadCount: 0 }],
      hasMore: false,
    })
    const ctx = renderProvider()
    await waitFor(() => expect(ctx.current.chats).toHaveLength(1))

    act(() => listener.onRemoved({ conversationId: 'g1', reason: 'REMOVED' }))

    await waitFor(() => expect(ctx.current.chats).toHaveLength(0))
    expect(ctx.current.removedChat).toMatchObject({ id: 'g1', reason: 'REMOVED' })
  })

  it('updates the name of a renamed group and does not count my own action as unread', async () => {
    getMyConversationsRequest.mockResolvedValue({
      items: [{ conversationId: 'g1', displayName: 'Trail', type: 'GROUP', unreadCount: 0 }],
      hasMore: false,
    })
    const ctx = renderProvider()
    await waitFor(() => expect(ctx.current.chats).toHaveLength(1))

    act(() => listener.onMessage({
      id: 'm1', conversationId: 'g1', type: 'SYSTEM', content: 'ana cambió el nombre', senderUsername: null,
      sentAt: '2026-10-27T10:00:00', systemPayload: { action: 'GROUP_RENAMED', actor: 'ana', name: 'Montaña' },
    }))

    await waitFor(() => expect(ctx.current.chats[0].name).toBe('Montaña'))
    expect(ctx.current.chats[0].unreadCount).toBe(0)
    expect(ctx.current.chatMessages.g1[0].type).toBe('SYSTEM')
  })
})

describe('ConversationsProvider moderation deletes (T20d)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    listener.onMessage = null
    listener.onDeleted = null
  })

  it('turns a deleted message into a notice and asks the server for the new preview', async () => {
    getConversationMessagesRequest.mockResolvedValue({
      items: [
        { id: 1, content: 'hola', senderUsername: 'bea', sentAt: '2026-10-22T10:00:00Z' },
        { id: 2, content: 'insulto', senderUsername: 'cris', sentAt: '2026-10-22T10:01:00Z' },
      ],
      hasMore: false,
      nextBefore: null,
    })
    const ctx = renderProvider()
    await waitFor(() => expect(listener.onDeleted).toBeTypeOf('function'))
    await act(async () => {
      await ctx.current.loadConversationMessages(7)
    })
    getMyConversationsRequest.mockClear()

    act(() => listener.onDeleted({ conversationId: 7, messageId: 2 }))

    const [kept, deleted] = ctx.current.chatMessages[7]
    expect(kept).toMatchObject({ id: 1, content: 'hola' })
    expect(deleted).toMatchObject({ id: 2, deleted: true, content: '' })
    await waitFor(() => expect(getMyConversationsRequest).toHaveBeenCalled())
  })

  it('ignores deletions of chats or messages that are not loaded', async () => {
    const ctx = renderProvider()
    await waitFor(() => expect(listener.onDeleted).toBeTypeOf('function'))
    getMyConversationsRequest.mockClear()

    act(() => listener.onDeleted({ conversationId: 9, messageId: 1 }))

    expect(ctx.current.chatMessages).toEqual({})
  })
})

describe('ensurePrivateConversation lookup failure (BUG-054)', () => {
  it('propagates a lookup error other than "not found" instead of trying to create', async () => {
    vi.clearAllMocks()
    getPrivateConversationRequest.mockRejectedValueOnce(new Error('Error obteniendo conversación privada'))
    const ctx = renderProvider()

    await expect(ctx.current.ensurePrivateConversation({ id: null, name: 'bea' }))
      .rejects.toThrow('Error obteniendo conversación privada')
    expect(createPrivateConversationRequest).not.toHaveBeenCalled()
  })

  it('creates the conversation when the lookup finds none (404 -> null)', async () => {
    vi.clearAllMocks()
    getPrivateConversationRequest.mockResolvedValueOnce(null)
    createPrivateConversationRequest.mockResolvedValueOnce({ conversationId: 'c1', type: 'INDIVIDUAL', username: 'bea' })
    const ctx = renderProvider()

    const chat = await ctx.current.ensurePrivateConversation({ id: null, name: 'bea' })

    expect(chat.id).toBe('c1')
  })

  it('writes to her username and keeps her full name as the title (T108)', async () => {
    vi.clearAllMocks()
    getPrivateConversationRequest.mockResolvedValueOnce(null)
    createPrivateConversationRequest.mockResolvedValueOnce({ conversationId: 'c1' })
    const ctx = renderProvider()

    const chat = await ctx.current.ensurePrivateConversation({ id: null, name: 'Bea Souto', username: 'bea' })

    expect(getPrivateConversationRequest).toHaveBeenCalledWith('bea')
    expect(createPrivateConversationRequest).toHaveBeenCalledWith('bea')
    expect(chat).toMatchObject({ id: 'c1', name: 'Bea Souto', username: 'bea' })
  })
})

describe('createGroupConversation refresh failure (BUG-056)', () => {
  it('returns a fallback chat instead of rejecting when the list refresh fails after creating the group', async () => {
    vi.clearAllMocks()
    createGroupConversationRequest.mockResolvedValueOnce({ conversationId: 'g1', groupImage: null })
    const ctx = renderProvider()
    await waitFor(() => expect(getMyConversationsRequest).toHaveBeenCalled())
    getMyConversationsRequest.mockRejectedValueOnce(new Error('Error obteniendo conversaciones'))

    const chat = await ctx.current.createGroupConversation({ groupName: 'Trail', users: ['bea'] })

    expect(chat).toMatchObject({ id: 'g1', type: 'GROUP', name: 'Trail' })
  })
})

describe('ConversationsProvider in-app banner (T55b, D-048)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    listener.onMessage = null
    dismissMessageBanner()
  })

  const loadChats = async (items) => {
    getMyConversationsRequest.mockResolvedValue({ items, hasMore: false })
    const ctx = renderProvider()
    await waitFor(() => expect(ctx.current?.chats?.length).toBe(items.length))
    return ctx
  }

  it('shows a message of another chat as a banner, with the group name', async () => {
    await loadChats([{ conversationId: 'g1', displayName: 'Trail Vigo', type: 'GROUP', unreadCount: 0 }])
    act(() => {
      listener.onMessage({ id: 1, conversationId: 'g1', content: 'salimos a las 8', senderUsername: 'bea', senderFullName: 'Bea', sentAt: '2026-11-20T10:00:00Z' })
    })
    expect(getMessageBanner()).toMatchObject({ conversationId: 'g1', title: 'Bea · Trail Vigo', text: 'salimos a las 8' })
  })

  it('no banner for her own messages, the open chat, a muted chat or group events', async () => {
    const ctx = await loadChats([
      { conversationId: 'open', displayName: 'bea', type: 'INDIVIDUAL', unreadCount: 0 },
      { conversationId: 'muted', displayName: 'eva', type: 'INDIVIDUAL', unreadCount: 0, mute: { muted: true, forever: true, mutedUntil: null } },
      { conversationId: 'g1', displayName: 'Trail Vigo', type: 'GROUP', unreadCount: 0 },
    ])
    act(() => ctx.current.setActiveChatId('open'))
    act(() => {
      listener.onMessage({ id: 1, conversationId: 'open', content: 'hola', senderUsername: 'bea', sentAt: '2026-11-20T10:00:00Z' })
      listener.onMessage({ id: 2, conversationId: 'muted', content: 'hola', senderUsername: 'eva', sentAt: '2026-11-20T10:00:00Z' })
      listener.onMessage({ id: 3, conversationId: 'g1', content: 'mío', senderUsername: 'ana', sentAt: '2026-11-20T10:00:00Z' })
      listener.onMessage({ id: 4, conversationId: 'g1', type: 'SYSTEM', systemPayload: { action: 'MEMBER_ADDED', actor: 'bea' }, sentAt: '2026-11-20T10:00:00Z' })
    })
    expect(getMessageBanner()).toBeNull()
  })

  it('no banner when the server marks the message as from someone she blocked, or as muted by her', async () => {
    const ctx = await loadChats([{ conversationId: 'g1', displayName: 'Trail Vigo', type: 'GROUP', unreadCount: 0 }])
    act(() => {
      listener.onMessage({ id: 1, conversationId: 'g1', content: 'hola', senderUsername: 'bea', blockedByMe: true, sentAt: '2026-11-20T10:00:00Z' })
      // A muted chat that is not in the loaded page of the list
      listener.onMessage({ id: 2, conversationId: 'older', content: 'hola', senderUsername: 'eva', mutedForMe: true, sentAt: '2026-11-20T10:00:00Z' })
    })
    expect(getMessageBanner()).toBeNull()
    // The chat keeps the mark to fold it (BUG-148)
    expect(ctx.current.chatMessages.g1[0].blockedByMe).toBe(true)
  })

  it('keeps the photo and full name of the author of a live message (BUG-162)', async () => {
    const ctx = await loadChats([{ conversationId: 'g1', displayName: 'Trail Vigo', type: 'GROUP', unreadCount: 0 }])
    act(() => ctx.current.setActiveChatId('g1'))
    act(() => {
      listener.onMessage({ id: 1, conversationId: 'g1', content: 'hola', senderUsername: 'bea', senderFullName: 'Bea Ríos',
        senderAvatarUrl: '/media/bea.jpg', sentAt: '2026-11-20T10:00:00Z' })
    })
    expect(ctx.current.chatMessages.g1[0]).toMatchObject({ senderFullName: 'Bea Ríos', senderAvatarUrl: '/media/bea.jpg' })
  })

  it('clears the banner on logout', async () => {
    const ctx = await loadChats([{ conversationId: 'g1', displayName: 'Trail Vigo', type: 'GROUP', unreadCount: 0 }])
    act(() => {
      listener.onMessage({ id: 1, conversationId: 'g1', content: 'hola', senderUsername: 'bea', sentAt: '2026-11-20T10:00:00Z' })
    })
    expect(getMessageBanner()).not.toBeNull()
    auth.isAuthenticated = false
    act(() => ctx.rerender())
    expect(getMessageBanner()).toBeNull()
  })
})


describe('ConversationsProvider message requests (T130)', () => {
  const summary = { conversationId: 'r1', displayName: 'Carla', username: 'carla', type: 'INDIVIDUAL', unreadCount: 0, lastMessage: 'hola', lastMessageAt: '2026-12-22T10:00:00Z' }

  beforeEach(() => {
    vi.clearAllMocks()
    getMyConversationsRequest.mockResolvedValue({ items: [], hasMore: false })
    getMessageRequestsRequest.mockResolvedValue({ items: [summary], hasMore: false, nextBefore: null })
    getMessageRequestCountRequest.mockResolvedValue(1)
  })

  it('keeps the requests out of the chat list and its counters', async () => {
    const ctx = renderProvider()
    await waitFor(() => expect(ctx.current.requestCount).toBe(1))
    expect(ctx.current.requests.map((r) => r.id)).toEqual(['r1'])
    expect(ctx.current.chats).toEqual([])
    expect(ctx.current.totalUnreadCount).toBe(0)
  })

  it('reads a request without telling whoever sent it', async () => {
    getConversationMessagesRequest.mockResolvedValue({ items: [{ id: 'm1', content: 'hola', senderUsername: 'carla' }], hasMore: false, nextBefore: null, request: true })
    const ctx = renderProvider()
    await waitFor(() => expect(ctx.current.requests).toHaveLength(1))
    await act(async () => { await ctx.current.loadConversationMessages('r1') })

    expect(ctx.current.requestFlags.r1).toEqual({ request: true, awaitingAcceptance: false })
    expect(markConversationReadRequest).not.toHaveBeenCalled()
    expect(auth.sendMessage).not.toHaveBeenCalled()
  })

  it('a message of a request goes into its chat, not the chat list', async () => {
    const ctx = renderProvider()
    await waitFor(() => expect(ctx.current.requests).toHaveLength(1))
    act(() => {
      listener.onRequest({ id: 'm2', conversationId: 'r1', content: 'otra cosa', senderUsername: 'carla', sentAt: '2026-12-22T10:05:00Z' })
    })

    expect(ctx.current.chatMessages.r1.map((m) => m.id)).toEqual(['m2'])
    expect(ctx.current.requests[0].lastMsg).toBe('otra cosa')
    expect(ctx.current.chats).toEqual([])
  })

  it('accepting moves the request to the chat list and marks it as read', async () => {
    const ctx = renderProvider()
    await waitFor(() => expect(ctx.current.requests).toHaveLength(1))
    getMessageRequestCountRequest.mockResolvedValue(0)
    await act(async () => { await ctx.current.acceptRequest('r1') })

    expect(acceptMessageRequestRequest).toHaveBeenCalledWith('r1')
    expect(ctx.current.requests).toEqual([])
    expect(ctx.current.chats.map((c) => c.id)).toEqual(['r1'])
    expect(ctx.current.requestFlags.r1).toEqual({ request: false, awaitingAcceptance: false })
    expect(markConversationReadRequest).toHaveBeenCalledWith('r1')
    await waitFor(() => expect(ctx.current.requestCount).toBe(0))
  })

  it('deleting forgets the request', async () => {
    const ctx = renderProvider()
    await waitFor(() => expect(ctx.current.requests).toHaveLength(1))
    await act(async () => { await ctx.current.deleteRequest('r1') })

    expect(deleteMessageRequestRequest).toHaveBeenCalledWith('r1')
    expect(ctx.current.requests).toEqual([])
    expect(ctx.current.chats).toEqual([])
  })

  it('her own request accepted by the other one stops waiting', async () => {
    getMessageRequestsRequest.mockResolvedValue({ items: [], hasMore: false, nextBefore: null })
    getMyConversationsRequest.mockResolvedValue({ items: [{ ...summary, conversationId: 'c2', awaitingAcceptance: true }], hasMore: false })
    const ctx = renderProvider()
    await waitFor(() => expect(ctx.current.chats).toHaveLength(1))
    expect(ctx.current.chats[0].awaitingAcceptance).toBe(true)

    act(() => { listener.onAccepted({ conversationId: 'c2' }) })
    expect(ctx.current.chats[0].awaitingAcceptance).toBe(false)
    expect(ctx.current.requestFlags.c2).toEqual({ request: false, awaitingAcceptance: false })
  })
})
