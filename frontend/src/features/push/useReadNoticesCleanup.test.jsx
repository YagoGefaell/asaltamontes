import { renderHook, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ConversationsContext } from '../messages/hooks/conversations.context'
import { NotificationsContext } from '../notifications/hooks/notifications.context'
import { closeTrayNotices, readTagFilter, useReadNoticesCleanup } from './useReadNoticesCleanup'

const notice = (tag) => ({ tag, close: vi.fn() })

function withTray(notices) {
  const registration = { getNotifications: vi.fn().mockResolvedValue(notices) }
  Object.defineProperty(navigator, 'serviceWorker', {
    configurable: true,
    value: { getRegistration: vi.fn().mockResolvedValue(registration) },
  })
}

afterEach(() => {
  delete navigator.serviceWorker
})

describe('readTagFilter (T55d)', () => {
  const chats = [{ id: 'a', unreadCount: 0 }, { id: 'b', unreadCount: 2 }]

  it('closes the chats with nothing unread and the one she has open, not the others', () => {
    const read = readTagFilter({ chats, activeChatId: 'b', notificationsUnread: 3 })
    expect(read('chat:a')).toBe(true)
    expect(read('chat:b')).toBe(true)
    expect(read('chat:c')).toBe(false) // not in the list: unknown
    expect(read('n:NEW_FOLLOWER:x')).toBe(false)
  })

  it('closes the bell notices only when nothing is unread there', () => {
    expect(readTagFilter({ chats: [], notificationsUnread: 0 })('n:POST_COMMENT:p')).toBe(true)
    expect(readTagFilter({ chats: [], notificationsUnread: undefined })('n:POST_COMMENT:p')).toBe(false)
  })

  it('leaves other notices alone (the test notice of T49c1, untagged ones)', () => {
    const read = readTagFilter({ chats, notificationsUnread: 0 })
    expect(read('')).toBe(false)
    expect(read('push-test')).toBe(false)
  })
})

describe('closeTrayNotices (T55d)', () => {
  it('closes only what the filter accepts', async () => {
    const a = notice('chat:a')
    const b = notice('chat:b')
    withTray([a, b])
    await closeTrayNotices((tag) => tag === 'chat:a')
    expect(a.close).toHaveBeenCalled()
    expect(b.close).not.toHaveBeenCalled()
  })

  it('does nothing and throws nothing without support', async () => {
    await expect(closeTrayNotices(() => true, {})).resolves.toBeUndefined()
  })
})

describe('useReadNoticesCleanup (T55d)', () => {
  function render(enabled, { chats, activeChatId = null, unreadCount = 1, loaded = true }) {
    return renderHook(() => useReadNoticesCleanup(enabled), {
      wrapper: ({ children }) => (
        <ConversationsContext.Provider value={{ chats, activeChatId }}>
          <NotificationsContext.Provider value={{ unreadCount, loaded }}>{children}</NotificationsContext.Provider>
        </ConversationsContext.Provider>
      ),
    })
  }

  it('closes the notices of the chat she opens', async () => {
    const open = notice('chat:b')
    const other = notice('chat:c')
    withTray([open, other])
    render(true, { chats: [{ id: 'b', unreadCount: 1 }, { id: 'c', unreadCount: 1 }], activeChatId: 'b' })
    await waitFor(() => expect(open.close).toHaveBeenCalled())
    expect(other.close).not.toHaveBeenCalled()
  })

  it('does nothing without a session', async () => {
    const open = notice('chat:b')
    withTray([open])
    render(false, { chats: [{ id: 'b', unreadCount: 0 }] })
    await new Promise((resolve) => setTimeout(resolve, 0))
    expect(open.close).not.toHaveBeenCalled()
  })

  it('closes the bell notices once the server says nothing is unread, never before it answered', async () => {
    const bell = notice('n:NEW_FOLLOWER:u1')
    withTray([bell])
    const before = render(true, { chats: [], unreadCount: 0, loaded: false })
    await new Promise((resolve) => setTimeout(resolve, 0))
    expect(bell.close).not.toHaveBeenCalled()
    before.unmount()

    render(true, { chats: [], unreadCount: 0, loaded: true })
    await waitFor(() => expect(bell.close).toHaveBeenCalled())
  })
})
