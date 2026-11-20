import { useContext, useEffect } from 'react'
import { ConversationsContext } from '../messages/hooks/conversations.context'
import { useNotifications } from '../notifications/hooks/useNotifications'

// Tags that the server gives to each push (PushContentFactory): one per chat, and `n:<TYPE>:<target>` for the bell
const CHAT_TAG = 'chat:'
const NOTIFICATION_TAG = 'n:'

/** Closes the notices in the tray whose tag `shouldClose` accepts. Best effort: without support it does nothing. */
export async function closeTrayNotices(shouldClose, nav = typeof navigator === 'undefined' ? undefined : navigator) {
  try {
    const registration = await nav?.serviceWorker?.getRegistration?.()
    const notices = (await registration?.getNotifications?.()) ?? []
    notices.filter((notice) => shouldClose(notice.tag ?? '')).forEach((notice) => notice.close())
  } catch {
    // The tray is a nicety: never breaks the app
  }
}

/**
 * Which tags are already read, from what the app knows: the chat she has open, the chats of the list with nothing unread
 * and, when the bell has nothing unread, every notification. A chat that is not in the list is left alone (its state is
 * unknown).
 */
export function readTagFilter({ chats = [], activeChatId = null, notificationsUnread }) {
  const readChats = new Set(chats.filter((chat) => !chat.unreadCount).map((chat) => String(chat.id)))
  if (activeChatId != null) readChats.add(String(activeChatId))
  const bellRead = notificationsUnread === 0
  return (tag) => {
    if (tag.startsWith(CHAT_TAG)) return readChats.has(tag.slice(CHAT_TAG.length))
    if (tag.startsWith(NOTIFICATION_TAG)) return bellRead
    return false
  }
}

/**
 * T55d: once she reads a chat or the bell in the app, its notices leave the tray of this device, as in WhatsApp. It runs
 * when the app's counts change (opening a chat, reading the bell, the list refreshed from the server), never on stale
 * data: on return to the app the list refreshes first. Reading on another device cannot clear this tray while the app
 * is closed (no silent push on iOS); the next time it opens, it does.
 */
export function useReadNoticesCleanup(enabled) {
  const { chats, activeChatId } = useContext(ConversationsContext) ?? {}
  const { unreadCount, loaded } = useNotifications() ?? {}
  // Until the server answered, 0 is "not known yet": closing then would empty the tray at startup
  const notificationsUnread = loaded ? unreadCount : undefined

  useEffect(() => {
    if (!enabled) return
    closeTrayNotices(readTagFilter({ chats, activeChatId, notificationsUnread }))
  }, [enabled, chats, activeChatId, notificationsUnread])
}
