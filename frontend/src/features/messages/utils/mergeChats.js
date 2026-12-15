import { isMuted } from './chatMute.js'

/**
 * Combines pages of the chat list (T10b). The server sends them most recent first, so:
 * - an older page goes after what is already loaded, skipping chats already there (a WebSocket message
 *   moved them up, and the local copy is newer);
 * - a fresh first page goes on top and replaces the copies of its chats; everything else is older.
 */
export function mergeChatPages(existing = [], page = [], { fresh = false } = {}) {
  if (fresh) {
    const freshIds = new Set(page.map((chat) => String(chat.id)))
    return [...page, ...existing.filter((chat) => !freshIds.has(String(chat.id)))]
  }
  const loadedIds = new Set(existing.map((chat) => String(chat.id)))
  return [...existing, ...page.filter((chat) => !loadedIds.has(String(chat.id)))]
}

/** Chats with something unread; muted ones do not count (T55c, D-049), as on the server. */
export function countUnreadChats(chats = []) {
  return chats.reduce((total, chat) => total + (chat.unreadCount > 0 && !isMuted(chat) ? 1 : 0), 0)
}

/** Chats with unread messages that are not loaded yet, from the server's total (for the navigation badge). */
export function unreadChatsElsewhere(serverUnreadChats, loadedChats) {
  return Math.max(0, (serverUnreadChats || 0) - countUnreadChats(loadedChats))
}

/** The two halves of the chat list (T67): chats of open events and private ones (with the groups of users). */
export const INBOXES = ['EVENTS', 'PRIVATE']

/** The half where a chat goes; a chat the server did not classify (built locally) is a private one. */
export function inboxOf(chat) {
  return chat?.inbox === 'EVENTS' ? 'EVENTS' : 'PRIVATE'
}

/** Chats of a half that the list shows: never an empty one (brief M-2), it appears with its first message. */
export function chatsOfInbox(chats = [], inbox) {
  return chats.filter((chat) => inboxOf(chat) === inbox && Boolean(chat.lastMessageAt))
}

/** Per half, the unread chats that are not loaded yet, from the counts of a page of the server. */
export function unreadElsewhereByInbox(page, loadedChats = []) {
  return {
    EVENTS: unreadChatsElsewhere(page?.unreadEventChats, loadedChats.filter((chat) => inboxOf(chat) === 'EVENTS')),
    PRIVATE: unreadChatsElsewhere(page?.unreadPrivateChats, loadedChats.filter((chat) => inboxOf(chat) === 'PRIVATE')),
  }
}
