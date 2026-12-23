import { formatEventDateTime, formatViewerDateTime } from '../../events/utils/eventFormat.js'
import { EVENT_ORIGINS } from '../../events/utils/eventOrigins.js'
import i18n from '../../../i18n/index.js'
import { intlLocale } from '../../../i18n/locale.js'

/** Types in the order of the settings page; the label of each switch is `notifications.types.<TYPE>`. */
const SETTING_TYPES = [
  'NEW_FOLLOWER', 'FOLLOW_REQUEST', 'FOLLOW_REQUEST_APPROVED', 'EVENT_JOINED', 'EVENT_FIRST_TIMER', 'EVENT_HOST_LEFT',
  'EVENT_UPDATED', 'EVENT_CANCELLED', 'WAITLIST_PROMOTED', 'EVENT_REMINDER', 'EVENT_DID_YOU_GO', 'COMMUNITY_EVENT_PUBLISHED',
  'ADDED_TO_GROUP', 'POST_COMMENT', 'POST_LIKED', 'COMMENT_LIKED',
]

/** The label of each switch, in the active language (read when shown: each property looks it up). */
export const NOTIFICATION_TYPE_LABELS = Object.defineProperties({}, Object.fromEntries(SETTING_TYPES.map((type) => [
  type,
  { enumerable: true, get: () => i18n.t(`notifications.types.${type}`) },
])))

const t = (key, values) => i18n.t(`notifications.text.${key}`, values)

function actorName(notification) {
  const actor = notification.actor
  if (!actor) return t('someone')
  return actor.fullName || `@${actor.username}`
}

function quoted(title) {
  return title ? `«${title}»` : t('anEvent')
}

// Time of the event at its own place (D-019) and, when the viewer's zone differs, in hers too
function eventWhen(payload, options) {
  if (!payload?.startsAt) return ''
  const { locale, viewerZone } = options
  const at = formatEventDateTime(payload.startsAt, payload.timeZone, locale, viewerZone)
  const mine = formatViewerDateTime(payload.startsAt, payload.timeZone, locale, viewerZone)
  return mine ? t('inYourZone', { at, mine }) : at
}

const CHANGED_PARTS = { startsAt: 'time', timezone: 'time', city: 'place', meetingPoint: 'place' }

/** «la hora», «el lugar» or both, in the order they changed */
function changedKey(changed) {
  const parts = [...new Set((changed || []).map((field) => CHANGED_PARTS[field]).filter(Boolean))]
  if (parts.length === 0) return 'updated'
  if (parts.length === 1) return parts[0] === 'time' ? 'updatedTime' : 'updatedPlace'
  return parts[0] === 'time' ? 'updatedTimePlace' : 'updatedPlaceTime'
}

/**
 * "ana y marta", "ana y 99 personas más" (T40c): the first names of a grouped notification, then how many more.
 * With one person it is just her name.
 */
function actorsLabel(notification) {
  const count = notification.actorCount || 1
  const recent = notification.recentActors?.length ? notification.recentActors : notification.actor ? [notification.actor] : []
  const name = (actor) => actor.fullName || `@${actor.username}`
  if (count <= 1 || recent.length === 0) return actorName(notification)
  if (count === 2 && recent.length >= 2) return t('actorsTwo', { first: name(recent[0]), second: name(recent[1]) })
  return t('actorsMore', { first: name(recent[0]), count: count - 1 })
}

/** Several people behind a grouped notification: the verb goes in the plural */
const isGroup = (notification) => (notification?.actorCount || 1) > 1

/**
 * The message of a notification, in the active language: the server only sends type + payload (D-019).
 * Returns { text, detail } (detail may be ''). `options` ({ locale, viewerZone }) is for tests.
 */
export function notificationText(notification, options = {}) {
  const payload = notification?.payload || {}
  // `count` picks the verb: «ha empezado» with one person, «han empezado» with several
  const count = isGroup(notification) ? 2 : 1
  const who = notification?.type ? actorsLabel(notification) : ''
  const event = quoted(payload.title)
  switch (notification?.type) {
    case 'NEW_FOLLOWER':
      return { text: t('newFollower', { who, count }), detail: '' }
    case 'FOLLOW_REQUEST':
      return { text: t('followRequest', { who }), detail: '' }
    case 'FOLLOW_REQUEST_APPROVED':
      return { text: t('followRequestApproved', { who }), detail: '' }
    case 'EVENT_JOINED':
      if (count > 1) return { text: t('eventJoined', { who, event, count }), detail: '' }
      return { text: t(payload.waitlisted ? 'eventJoinedWaitlist' : 'eventJoined', { who, event, count }), detail: '' }
    case 'EVENT_UPDATED':
      return { text: t(changedKey(payload.changed), { event }), detail: eventWhen(payload, options) }
    // T59d (V-3)
    case 'COMMUNITY_EVENT_PUBLISHED':
      return {
        // T75: a captain's own event in the community speaks as her, not as the community
        text: payload.hosted === false
          ? t('communityEventByMember', { who, event, community: payload.communityName || t('yourCommunity') })
          : t('communityEvent', { event, community: payload.communityName || t('yourCommunityStart') }),
        detail: eventWhen(payload, options),
      }
    case 'EVENT_MOVED_TO_DRAFT':
      return { text: t('movedToDraft', { event }), detail: t('movedToDraftDetail') }
    case 'EVENT_CANCELLED':
      return { text: t('eventCancelled', { event }), detail: payload.reason || '' }
    case 'WAITLIST_PROMOTED':
      return { text: t('waitlistPromoted', { event }), detail: eventWhen(payload, options) }
    case 'EVENT_REMINDER':
      return {
        text: t(payload.hoursBefore === 2 ? 'reminderSoon' : 'reminderTomorrow', { event }),
        detail: eventWhen(payload, options),
      }
    // T87a (D-067.1): to the organizer and the host
    case 'EVENT_FIRST_TIMER':
      return { text: t('firstTimer', { who, event, count }), detail: eventWhen(payload, options) }
    case 'EVENT_HOST_LEFT':
      return { text: t('hostLeft', { event }), detail: t('hostLeftDetail') }
    // T79a (D-063): the event is over
    case 'EVENT_DID_YOU_GO':
      return { text: t('didYouGo', { event }), detail: t('didYouGoDetail') }
    // T80c (D-065.4b): several occurrences of her series in a row without confirming she went
    case 'EVENT_SERIES_STILL_IN':
      return { text: t('seriesStillIn', { event }), detail: '' }
    // T130 (D-083): one per request, never per message
    case 'MESSAGE_REQUEST':
      return { text: t('messageRequest', { who }), detail: '' }
    case 'ADDED_TO_GROUP':
      return { text: t('addedToGroup', { who, group: payload.groupName || t('unnamed') }), detail: '' }
    case 'POST_COMMENT':
      return { text: t('postComment', { who, count }), detail: payload.excerpt || '' }
    // T55e (D-050): «A Ana y 4 más les gusta tu publicación»
    case 'POST_LIKED':
      return { text: t('postLiked', { who, count }), detail: '' }
    case 'COMMENT_LIKED':
      return { text: t('commentLiked', { who, count }), detail: payload.excerpt || '' }
    case 'COMMUNITY_JOIN_REQUEST':
      return { text: t('joinRequest', { who, count, community: payload.communityName || t('yourCommunity') }), detail: '' }
    case 'COMMUNITY_JOIN_APPROVED':
      return { text: t('joinApproved', { community: payload.communityName || t('theCommunity') }), detail: '' }
    case 'COMMUNITY_JOIN_REJECTED':
      return { text: t('joinRejected', { community: payload.communityName || t('theCommunity') }), detail: '' }
    // T66: her community was merged into another one, where she is now
    case 'COMMUNITY_MERGED':
      return {
        text: t('merged', { from: payload.fromName || t('yourCommunityStart'), community: payload.communityName || t('anotherCommunity') }),
        detail: '',
      }
    default:
      return { text: t('fallback'), detail: '' }
  }
}

/** Where a click goes: { to, state } for react-router's navigate, or null when there is nowhere to go. */
export function notificationDestination(notification) {
  const target = notification?.target
  // T40c: NEW_FOLLOWER targets the recipient herself: with several people the followers list, with one her profile
  if (notification?.type === 'NEW_FOLLOWER') {
    if (isGroup(notification) || !notification.actor) return { to: '/me/followers' }
    return { to: `/users/${encodeURIComponent(notification.actor.username)}` }
  }
  if (!target?.ref) return null
  const ref = encodeURIComponent(target.ref)
  switch (target.type) {
    case 'EVENT':
      // T80c: the reminder of an occurrence opens it with «Esta semana no puedo» at hand
      return {
        to: `/events/${ref}${notification.type === 'EVENT_REMINDER' && notification.payload?.skipWeek ? '?week=ask' : ''}`,
        state: { origin: EVENT_ORIGINS.NOTIFICATION },
      }
    case 'COMMUNITY':
      // Moderation staff land on the pending requests
      if (notification.type === 'COMMUNITY_JOIN_REQUEST') return { to: `/communities/${ref}/settings/requests` }
      return { to: `/communities/${ref}` }
    case 'POST':
      // A like opens the post itself; a comment opens its comments
      return { to: notification.type === 'POST_LIKED' ? `/posts/${ref}` : `/posts/${ref}?comments=1` }
    case 'COMMENT': {
      // T55e: a liked comment opens its post with the comments (the post is in the payload)
      const post = notification.payload?.postId
      return post ? { to: `/posts/${encodeURIComponent(post)}?comments=1` } : null
    }
    case 'USER':
      return { to: `/users/${ref}` }
    case 'CONVERSATION':
      // T130: a request is not in the chat list; Messages finds it among her requests, as from a push
      if (notification.type === 'MESSAGE_REQUEST') return { to: `/messages?conversation=${ref}` }
      // Messages opens the chat from this state
      return {
        to: '/messages',
        state: { selectedConversation: { conversationId: target.ref, name: notification.payload?.groupName } },
      }
    default:
      return null
  }
}

/** Relative age for the list ("ahora", "hace 5 min", "hace 3 h", "hace 2 d", then the date). */
export function formatAge(iso, now = Date.now(), locale = intlLocale()) {
  const seconds = Math.max(0, Math.floor((now - new Date(iso).getTime()) / 1000))
  if (seconds < 60) return i18n.t('notifications.age.now')
  const minutes = Math.floor(seconds / 60)
  if (minutes < 60) return i18n.t('notifications.age.minutes', { count: minutes })
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return i18n.t('notifications.age.hours', { count: hours })
  const days = Math.floor(hours / 24)
  if (days < 7) return i18n.t('notifications.age.days', { count: days })
  return new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'short' }).format(new Date(iso))
}
