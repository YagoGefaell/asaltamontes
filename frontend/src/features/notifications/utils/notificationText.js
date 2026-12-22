import { formatEventDateTime, formatViewerDateTime } from '../../events/utils/eventFormat.js'
import { EVENT_ORIGINS } from '../../events/utils/eventOrigins.js'

/** Types in the order of the settings page, with the label of each switch. */
export const NOTIFICATION_TYPE_LABELS = {
  NEW_FOLLOWER: 'Alguien empieza a seguirme',
  FOLLOW_REQUEST: 'Alguien pide seguirme (perfil privado)',
  FOLLOW_REQUEST_APPROVED: 'Aceptan mi solicitud de seguimiento',
  EVENT_JOINED: 'Alguien se apunta a una quedada mía',
  EVENT_FIRST_TIMER: 'Alguien viene por primera vez a una quedada mía',
  EVENT_HOST_LEFT: 'La anfitriona de una quedada mía se desapunta',
  EVENT_UPDATED: 'Cambian la hora o el lugar de una quedada en la que estoy',
  EVENT_CANCELLED: 'Se cancela una quedada en la que estoy',
  WAITLIST_PROMOTED: 'Consigo plaza desde la lista de espera',
  EVENT_REMINDER: 'Recordatorios de quedadas (24 h y 2 h antes)',
  EVENT_DID_YOU_GO: 'Me preguntan si fui a una quedada en la que estaba',
  COMMUNITY_EVENT_PUBLISHED: 'Una comunidad mía publica una quedada',
  ADDED_TO_GROUP: 'Me añaden a un grupo',
  POST_COMMENT: 'Comentan una publicación mía',
  POST_LIKED: 'Les gusta una publicación mía',
  COMMENT_LIKED: 'Les gusta un comentario mío',
}

const FALLBACK = 'Tienes una notificación nueva'

function actorName(notification) {
  const actor = notification.actor
  if (!actor) return 'Alguien'
  return actor.fullName || `@${actor.username}`
}

function quoted(title) {
  return title ? `«${title}»` : 'una quedada'
}

// Time of the event at its own place (D-019) and, when the viewer's zone differs, in hers too
function eventWhen(payload, options) {
  if (!payload?.startsAt) return ''
  const { locale, viewerZone } = options
  const at = formatEventDateTime(payload.startsAt, payload.timeZone, locale, viewerZone)
  const mine = formatViewerDateTime(payload.startsAt, payload.timeZone, locale, viewerZone)
  return mine ? `${at} · en tu zona: ${mine}` : at
}

const CHANGED_LABELS = { startsAt: 'la hora', timezone: 'la hora', city: 'el lugar', meetingPoint: 'el lugar' }

function changedText(changed) {
  const parts = [...new Set((changed || []).map((field) => CHANGED_LABELS[field]).filter(Boolean))]
  if (parts.length === 0) return 'ha cambiado'
  return `ha cambiado ${parts.join(' y ')}`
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
  if (count === 2 && recent.length >= 2) return `${name(recent[0])} y ${name(recent[1])}`
  const others = count - 1
  return `${name(recent[0])} y ${others} ${others === 1 ? 'persona' : 'personas'} más`
}

/** Several people behind a grouped notification: the verb goes in the plural */
const isGroup = (notification) => (notification?.actorCount || 1) > 1

/**
 * The message of a notification, in Spanish: the server only sends type + payload (D-019).
 * Returns { text, detail } (detail may be ''). `options` ({ locale, viewerZone }) is for tests.
 */
export function notificationText(notification, options = {}) {
  const payload = notification?.payload || {}
  const plural = isGroup(notification)
  const who = notification?.type ? actorsLabel(notification) : ''
  switch (notification?.type) {
    case 'NEW_FOLLOWER':
      return { text: `${who} ${plural ? 'han empezado' : 'ha empezado'} a seguirte`, detail: '' }
    case 'FOLLOW_REQUEST':
      return { text: `${who} quiere seguirte`, detail: '' }
    case 'FOLLOW_REQUEST_APPROVED':
      return { text: `${who} ha aceptado tu solicitud de seguimiento`, detail: '' }
    case 'EVENT_JOINED':
      if (plural) return { text: `${who} se han apuntado a ${quoted(payload.title)}`, detail: '' }
      return {
        text: payload.waitlisted
          ? `${who} se ha apuntado a la lista de espera de ${quoted(payload.title)}`
          : `${who} se ha apuntado a ${quoted(payload.title)}`,
        detail: '',
      }
    case 'EVENT_UPDATED':
      return { text: `${quoted(payload.title)} ${changedText(payload.changed)}`, detail: eventWhen(payload, options) }
    // T59d (V-3)
    case 'COMMUNITY_EVENT_PUBLISHED':
      return {
        // T75: a captain's own event in the community speaks as her, not as the community
        text: payload.hosted === false
          ? `${who} ha publicado ${quoted(payload.title)} en «${payload.communityName || 'tu comunidad'}»`
          : `«${payload.communityName || 'Tu comunidad'}» ha publicado ${quoted(payload.title)}`,
        detail: eventWhen(payload, options),
      }
    case 'EVENT_MOVED_TO_DRAFT':
      return {
        text: `${quoted(payload.title)} ha vuelto a borrador`,
        detail: 'Para publicarla, añade el punto en el mapa, la distancia, el nivel y el terreno',
      }
    case 'EVENT_CANCELLED':
      return { text: `${quoted(payload.title)} se ha cancelado`, detail: payload.reason || '' }
    case 'WAITLIST_PROMOTED':
      return { text: `¡Ya tienes plaza en ${quoted(payload.title)}!`, detail: eventWhen(payload, options) }
    case 'EVENT_REMINDER':
      return {
        text: payload.hoursBefore === 2
          ? `${quoted(payload.title)} empieza en 2 horas`
          : `Mañana tienes ${quoted(payload.title)}`,
        detail: eventWhen(payload, options),
      }
    // T87a (D-067.1): to the organizer and the host
    case 'EVENT_FIRST_TIMER':
      return {
        text: `${who} ${plural ? 'vienen' : 'viene'} por primera vez a ${quoted(payload.title)}`,
        detail: eventWhen(payload, options),
      }
    case 'EVENT_HOST_LEFT':
      return { text: `La anfitriona de ${quoted(payload.title)} se ha desapuntado`, detail: 'Elige otra entre las que van' }
    // T79a (D-063): the event is over
    case 'EVENT_DID_YOU_GO':
      return { text: `¿Fuiste a ${quoted(payload.title)}?`, detail: 'Cuéntanos si estuviste: solo lo ve quien organiza' }
    // T80c (D-065.4b): several occurrences of her series in a row without confirming she went
    case 'EVENT_SERIES_STILL_IN':
      return { text: `¿Sigues en ${quoted(payload.title)}?`, detail: '' }
    // T130 (D-083): one per request, never per message
    case 'MESSAGE_REQUEST':
      return { text: `${who} quiere hablarte`, detail: '' }
    case 'ADDED_TO_GROUP':
      return { text: `${who} te ha añadido al grupo «${payload.groupName || 'sin nombre'}»`, detail: '' }
    case 'POST_COMMENT':
      return { text: `${who} ${plural ? 'han comentado' : 'ha comentado'} tu publicación`, detail: payload.excerpt || '' }
    // T55e (D-050): «A Ana y 4 más les gusta tu publicación»
    case 'POST_LIKED':
      return { text: `A ${who} ${plural ? 'les gusta' : 'le gusta'} tu publicación`, detail: '' }
    case 'COMMENT_LIKED':
      return { text: `A ${who} ${plural ? 'les gusta' : 'le gusta'} tu comentario`, detail: payload.excerpt || '' }
    case 'COMMUNITY_JOIN_REQUEST':
      return { text: `${who} ${plural ? 'quieren' : 'quiere'} unirse a «${payload.communityName || 'tu comunidad'}»`, detail: '' }
    case 'COMMUNITY_JOIN_APPROVED':
      return { text: `Tu solicitud para unirte a «${payload.communityName || 'la comunidad'}» ha sido aceptada`, detail: '' }
    case 'COMMUNITY_JOIN_REJECTED':
      return { text: `Tu solicitud para unirte a «${payload.communityName || 'la comunidad'}» no ha sido aceptada`, detail: '' }
    // T66: her community was merged into another one, where she is now
    case 'COMMUNITY_MERGED':
      return { text: `«${payload.fromName || 'Tu comunidad'}» ahora es «${payload.communityName || 'otra comunidad'}»`, detail: '' }
    default:
      return { text: FALLBACK, detail: '' }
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
export function formatAge(iso, now = Date.now(), locale) {
  const seconds = Math.max(0, Math.floor((now - new Date(iso).getTime()) / 1000))
  if (seconds < 60) return 'ahora'
  const minutes = Math.floor(seconds / 60)
  if (minutes < 60) return `hace ${minutes} min`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `hace ${hours} h`
  const days = Math.floor(hours / 24)
  if (days < 7) return `hace ${days} d`
  return new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'short' }).format(new Date(iso))
}
