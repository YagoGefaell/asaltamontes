import { describe, expect, it } from 'vitest'
import { isMuted } from './chatMute'
import { countUnreadChats } from './mergeChats'

const now = new Date('2026-11-20T10:00:00Z').getTime()

describe('chat mute (T55c, D-049)', () => {
  it('is on or off; an end date, if one ever comes, is honoured', () => {
    expect(isMuted({ mute: { muted: true, forever: true, mutedUntil: null } }, now)).toBe(true)
    expect(isMuted({ mute: { muted: true, forever: false, mutedUntil: '2026-11-20T18:00:00Z' } }, now)).toBe(true)
    expect(isMuted({ mute: { muted: true, forever: false, mutedUntil: '2026-11-20T09:59:00Z' } }, now)).toBe(false)
    expect(isMuted({ mute: { muted: false } }, now)).toBe(false)
    expect(isMuted({}, now)).toBe(false)
  })

  it('muted chats leave the unread counter', () => {
    const chats = [
      { id: 'a', unreadCount: 2 },
      { id: 'b', unreadCount: 1, mute: { muted: true, forever: true } },
      { id: 'c', unreadCount: 0 },
    ]
    expect(countUnreadChats(chats)).toBe(1)
  })
})
