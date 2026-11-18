import { useContext, useEffect } from 'react'
import { ConversationsContext } from '../messages/hooks/conversations.context'
import { useNotifications } from '../notifications/hooks/useNotifications'

/**
 * Sets the badge of the app icon (Badging API) to `count`, or clears it at 0. Without the API (most desktop
 * browsers, iOS outside the installed app) it does nothing and raises no error.
 */
export function applyAppBadge(count) {
  if (typeof navigator === 'undefined') return
  try {
    const result = count > 0
      ? navigator.setAppBadge?.(count)
      : (navigator.clearAppBadge ?? navigator.setAppBadge)?.call(navigator, 0)
    // The API answers with a promise that can reject (permission not granted yet)
    result?.catch?.(() => {})
  } catch {
    /* the badge is a nicety: never breaks the app */
  }
}

/**
 * T49b (D-046): the icon of the app shows what the bell and the messages icon of Home add up to: notifications not
 * seen plus chats with unread messages. Without a session the badge is cleared. The service worker sets it too when
 * a push arrives with the app closed (push-sw.js); this keeps it right while the app is open and when she reads.
 */
export function useAppBadge(enabled) {
  const { totalUnreadCount = 0 } = useContext(ConversationsContext) ?? {}
  const { unreadCount = 0 } = useNotifications() ?? {}
  const total = enabled ? Math.max(0, (totalUnreadCount || 0) + (unreadCount || 0)) : 0

  useEffect(() => {
    applyAppBadge(total)
  }, [total])
}
