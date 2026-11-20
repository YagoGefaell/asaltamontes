import { describe, expect, it } from 'vitest'
import { isMuted, muteText } from './chatMute'
import { countUnreadChats } from './mergeChats'

const now = new Date('2026-11-20T10:00:00Z')
const until = (iso) => ({ mute: { muted: true, forever: false, mutedUntil: iso } })

describe('chat mute (T55c, D-049)', () => {
  it('is muted for good, or until a moment still to come', () => {
    expect(isMuted({ mute: { muted: true, forever: true, mutedUntil: null } }, now.getTime())).toBe(true)
    expect(isMuted(until('2026-11-20T18:00:00Z'), now.getTime())).toBe(true)
    expect(isMuted(until('2026-11-20T09:59:00Z'), now.getTime())).toBe(false)
    expect(isMuted({ mute: { muted: false } }, now.getTime())).toBe(false)
    expect(isMuted({}, now.getTime())).toBe(false)
  })

  it('says until when', () => {
    expect(muteText({ mute: { muted: true, forever: true } }, now)).toBe('Silenciado')
    expect(muteText(until('2026-11-20T18:00:00Z'), now)).toMatch(/^Silenciado hasta las \d{2}:\d{2}$/)
    expect(muteText(until('2026-11-27T18:00:00Z'), now)).toMatch(/^Silenciado hasta el /)
    expect(muteText({}, now)).toBe('')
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
