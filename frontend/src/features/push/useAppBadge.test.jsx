import { renderHook } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ConversationsContext } from '../messages/hooks/conversations.context'
import { NotificationsContext } from '../notifications/hooks/notifications.context'
import { useAppBadge } from './useAppBadge'

function wrapper({ children, chats = 0, notifications = 0 }) {
  return (
    <ConversationsContext.Provider value={{ totalUnreadCount: chats }}>
      <NotificationsContext.Provider value={{ unreadCount: notifications }}>{children}</NotificationsContext.Provider>
    </ConversationsContext.Provider>
  )
}

/** renderHook whose provider reads its counters from the props, so a rerender changes them. */
let currentCounts = {}

function render(enabled) {
  return renderHook(({ on }) => useAppBadge(on), {
    initialProps: { on: enabled },
    wrapper: ({ children }) => wrapper({ children, ...currentCounts }),
  })
}

function withSupport() {
  navigator.setAppBadge = vi.fn().mockResolvedValue(undefined)
  navigator.clearAppBadge = vi.fn().mockResolvedValue(undefined)
}

afterEach(() => {
  delete navigator.setAppBadge
  delete navigator.clearAppBadge
  currentCounts = {}
})

describe('useAppBadge', () => {
  it('shows the unread chats plus the unseen notifications on the icon', () => {
    withSupport()
    currentCounts = { chats: 2, notifications: 3 }

    render(true)

    expect(navigator.setAppBadge).toHaveBeenCalledWith(5)
    expect(navigator.clearAppBadge).not.toHaveBeenCalled()
  })

  it('clears the badge when nothing is pending', () => {
    withSupport()

    render(true)

    expect(navigator.clearAppBadge).toHaveBeenCalled()
    expect(navigator.setAppBadge).not.toHaveBeenCalled()
  })

  it('clears the badge without a session, whatever the counters say', () => {
    withSupport()
    currentCounts = { chats: 4 }

    render(false)

    expect(navigator.clearAppBadge).toHaveBeenCalled()
    expect(navigator.setAppBadge).not.toHaveBeenCalled()
  })

  it('updates when the counters change, down to clearing it when she has read everything', () => {
    withSupport()
    currentCounts = { chats: 1, notifications: 1 }
    const { rerender } = render(true)
    expect(navigator.setAppBadge).toHaveBeenLastCalledWith(2)

    currentCounts = { chats: 0, notifications: 1 }
    rerender({ on: true })
    expect(navigator.setAppBadge).toHaveBeenLastCalledWith(1)

    currentCounts = {}
    rerender({ on: true })
    expect(navigator.clearAppBadge).toHaveBeenCalledTimes(1)
  })

  it('does nothing, and raises nothing, without the Badging API', () => {
    currentCounts = { chats: 2 }

    expect(() => render(true)).not.toThrow()
  })

  it('ignores a rejected promise of the API', async () => {
    navigator.setAppBadge = vi.fn().mockRejectedValue(new Error('denied'))
    currentCounts = { chats: 1 }

    expect(() => render(true)).not.toThrow()
    await Promise.resolve()
    expect(navigator.setAppBadge).toHaveBeenCalledWith(1)
  })
})
