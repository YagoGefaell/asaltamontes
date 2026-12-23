import { describe, expect, it } from 'vitest'
import { formatAge, NOTIFICATION_TYPE_LABELS, notificationDestination, notificationText } from './notificationText.js'
import i18n from '../../../i18n/index.js'

const ana = { username: 'ana', fullName: 'Ana Ruiz' }
const event = { title: 'Trail nocturno', startsAt: '2026-11-01T22:30:00Z', timeZone: 'Asia/Tokyo' }
const opts = { locale: 'es-ES', viewerZone: 'Europe/Madrid' }

describe('notificationText', () => {
  it('follower', () => {
    expect(notificationText({ type: 'NEW_FOLLOWER', actor: ana, payload: {} })).toEqual({
      text: 'Ana Ruiz ha empezado a seguirte', detail: '',
    })
  })

  it('follow requests of a private profile (T23a)', () => {
    expect(notificationText({ type: 'FOLLOW_REQUEST', actor: ana, payload: {} }).text).toBe('Ana Ruiz quiere seguirte')
    expect(notificationText({ type: 'FOLLOW_REQUEST_APPROVED', actor: ana, payload: {} }).text)
      .toBe('Ana Ruiz ha aceptado tu solicitud de seguimiento')
    const target = { type: 'USER', ref: 'ana' }
    expect(notificationDestination({ type: 'FOLLOW_REQUEST', target }).to).toBe('/users/ana')
    expect(notificationDestination({ type: 'FOLLOW_REQUEST_APPROVED', target }).to).toBe('/users/ana')
  })

  it('falls back to @username when there is no full name', () => {
    expect(notificationText({ type: 'NEW_FOLLOWER', actor: { username: 'ana' }, payload: {} }).text).toBe('@ana ha empezado a seguirte')
  })

  it('someone joins, or joins the waitlist', () => {
    expect(notificationText({ type: 'EVENT_JOINED', actor: ana, payload: { title: 'Trail' } }).text)
      .toBe('Ana Ruiz se ha apuntado a «Trail»')
    expect(notificationText({ type: 'EVENT_JOINED', actor: ana, payload: { title: 'Trail', waitlisted: true } }).text)
      .toBe('Ana Ruiz se ha apuntado a la lista de espera de «Trail»')
  })

  it('an updated event says what changed and shows the time at the event place and in the viewer zone', () => {
    const result = notificationText({ type: 'EVENT_UPDATED', payload: { ...event, changed: ['startsAt', 'meetingPoint'] } }, opts)
    expect(result.text).toBe('«Trail nocturno» ha cambiado la hora y el lugar')
    // 22:30 UTC is 07:30 (+1 day) in Tokyo and 23:30 in Madrid
    expect(result.detail).toContain('07:30')
    expect(result.detail).toContain('Asia/Tokyo')
    expect(result.detail).toContain('23:30')
  })

  it('reminders say how long is left and show the time at the event place and in the viewer zone', () => {
    const tomorrow = notificationText({ type: 'EVENT_REMINDER', payload: { ...event, hoursBefore: 24 } }, opts)
    expect(tomorrow.text).toBe('Mañana tienes «Trail nocturno»')
    expect(tomorrow.detail).toContain('07:30')
    expect(tomorrow.detail).toContain('23:30')
    expect(notificationText({ type: 'EVENT_REMINDER', payload: { ...event, hoursBefore: 2 } }, opts).text)
      .toBe('«Trail nocturno» empieza en 2 horas')
  })

  it('does not repeat the time when the viewer is in the event zone', () => {
    const result = notificationText({ type: 'WAITLIST_PROMOTED', payload: event }, { locale: 'es-ES', viewerZone: 'Asia/Tokyo' })
    expect(result.text).toBe('¡Ya tienes plaza en «Trail nocturno»!')
    expect(result.detail).not.toContain('en tu zona')
  })

  it('event moved back to draft (T57b)', () => {
    expect(notificationText({ type: 'EVENT_MOVED_TO_DRAFT', payload: { title: 'Trail' } }))
      .toEqual({ text: '«Trail» ha vuelto a borrador', detail: 'Para publicarla, añade el punto en el mapa, la distancia, el nivel y el terreno' })
  })

  it('«¿Fuiste?» once the event is over (T79a)', () => {
    expect(notificationText({ type: 'EVENT_DID_YOU_GO', payload: { title: 'Trail' } }))
      .toEqual({ text: '¿Fuiste a «Trail»?', detail: 'Cuéntanos si estuviste: solo lo ve quien organiza' })
    expect(NOTIFICATION_TYPE_LABELS.EVENT_DID_YOU_GO).toBeTruthy()
  })

  it('«¿Sigues en la serie?» and the reminder of an occurrence open it with «Esta semana no puedo» at hand (T80c)', () => {
    const target = { type: 'EVENT', ref: 'e-1' }
    expect(notificationText({ type: 'EVENT_SERIES_STILL_IN', payload: { title: 'Martes' } }))
      .toEqual({ text: '¿Sigues en «Martes»?', detail: '' })
    expect(notificationDestination({ type: 'EVENT_SERIES_STILL_IN', target, payload: {} }).to).toBe('/events/e-1')
    expect(notificationDestination({ type: 'EVENT_REMINDER', target, payload: { hoursBefore: 24, skipWeek: true } }).to)
      .toBe('/events/e-1?week=ask')
    expect(notificationDestination({ type: 'EVENT_REMINDER', target, payload: { hoursBefore: 24 } }).to).toBe('/events/e-1')
    // Not a switch of its own in the settings
    expect(NOTIFICATION_TYPE_LABELS.EVENT_SERIES_STILL_IN).toBeUndefined()
  })

  it('a newcomer and a host who left (T87a): open the event', () => {
    const first = { type: 'EVENT_FIRST_TIMER', actor: { username: 'ana', fullName: 'Ana' },
      target: { type: 'EVENT', ref: 'e-1' }, payload: { title: 'Trail' } }
    expect(notificationText(first).text).toBe('Ana viene por primera vez a «Trail»')
    expect(notificationText({ ...first, actorCount: 2, recentActors: [{ username: 'ana', fullName: 'Ana' }, { username: 'bea', fullName: 'Bea' }] }).text)
      .toMatch(/vienen por primera vez a «Trail»$/)
    expect(notificationDestination(first)).toEqual({ to: '/events/e-1', state: { origin: 'NOTIFICATION' } })
    expect(notificationText({ type: 'EVENT_HOST_LEFT', payload: { title: 'Trail' } }).text)
      .toBe('La anfitriona de «Trail» se ha desapuntado')
  })

  it('her community published an event (T59d, V-3): opens the event', () => {
    const n = { type: 'COMMUNITY_EVENT_PUBLISHED', target: { type: 'EVENT', ref: 'e-1' },
      payload: { title: 'Escaleras', communityName: 'Asaltamontes Vigo', startsAt: '2026-12-02T18:30:00Z', timeZone: 'Europe/Madrid' } }
    expect(notificationText(n).text).toBe('«Asaltamontes Vigo» ha publicado «Escaleras»')
    expect(notificationText(n).detail).not.toBe('')
    expect(notificationDestination(n)).toEqual({ to: '/events/e-1', state: { origin: 'NOTIFICATION' } })
    expect(NOTIFICATION_TYPE_LABELS.COMMUNITY_EVENT_PUBLISHED).toBe('Una comunidad mía publica una quedada')
  })

  it('a captain\'s own event in the community speaks as her, not as the community (T75)', () => {
    const n = { type: 'COMMUNITY_EVENT_PUBLISHED', actor: { username: 'lucia', fullName: 'Lucía' },
      payload: { title: 'Escaleras', communityName: 'Trail Vigo', hosted: false } }
    expect(notificationText(n).text).toBe('Lucía ha publicado «Escaleras» en «Trail Vigo»')
  })

  it('cancelled event shows the reason', () => {
    expect(notificationText({ type: 'EVENT_CANCELLED', payload: { title: 'Trail', reason: 'Viento' } }))
      .toEqual({ text: '«Trail» se ha cancelado', detail: 'Viento' })
  })

  it('added to a group', () => {
    expect(notificationText({ type: 'ADDED_TO_GROUP', actor: ana, payload: { groupName: 'Domingueras' } }).text)
      .toBe('Ana Ruiz te ha añadido al grupo «Domingueras»')
  })

  it('a message request (T130)', () => {
    expect(notificationText({ type: 'MESSAGE_REQUEST', actor: ana }).text).toBe('Ana Ruiz quiere hablarte')
  })

  it('comment on a post', () => {
    expect(notificationText({ type: 'POST_COMMENT', actor: ana, payload: { excerpt: '¡Qué bonita ruta!' } }))
      .toEqual({ text: 'Ana Ruiz ha comentado tu publicación', detail: '¡Qué bonita ruta!' })
  })

  it('her community was merged into another one (T66): opens the one she is now in', () => {
    const merged = { type: 'COMMUNITY_MERGED', target: { type: 'COMMUNITY', ref: 'vigo-y-alrededores-esp' },
      payload: { fromName: 'Vigo y alrededores', communityName: 'Asaltamontes Vigo' } }
    expect(notificationText(merged)).toEqual({ text: '«Vigo y alrededores» ahora es «Asaltamontes Vigo»', detail: '' })
    expect(notificationDestination(merged)).toEqual({ to: '/communities/vigo-y-alrededores-esp' })
    expect(NOTIFICATION_TYPE_LABELS.COMMUNITY_MERGED).toBeUndefined()
  })

  it('unknown types still render something', () => {
    expect(notificationText({ type: 'FUTURE_TYPE' }).text).toBe('Tienes una notificación nueva')
  })
})

describe('notificationDestination', () => {
  it('maps each target type to a route', () => {
    expect(notificationDestination({ target: { type: 'EVENT', ref: 'u-1' } })).toEqual({ to: '/events/u-1', state: { origin: 'NOTIFICATION' } })
    expect(notificationDestination({ type: 'POST_COMMENT', target: { type: 'POST', ref: 'p-1' } })).toEqual({ to: '/posts/p-1?comments=1' })
    expect(notificationDestination({ target: { type: 'COMMUNITY', ref: 'trail-vigo' } })).toEqual({ to: '/communities/trail-vigo' })
    expect(notificationDestination({ target: { type: 'USER', ref: 'ana' } })).toEqual({ to: '/users/ana' })
  })

  it('opens a chat through the Messages state', () => {
    const destination = notificationDestination({ target: { type: 'CONVERSATION', ref: 'c-1' }, payload: { groupName: 'G' } })
    expect(destination.to).toBe('/messages')
    expect(destination.state.selectedConversation).toEqual({ conversationId: 'c-1', name: 'G' })
  })

  it('opens a message request by its link, as a push does (T130)', () => {
    expect(notificationDestination({ type: 'MESSAGE_REQUEST', target: { type: 'CONVERSATION', ref: 'c-1' } }))
      .toEqual({ to: '/messages?conversation=c-1' })
  })

  it('has nowhere to go without a target', () => {
    expect(notificationDestination({ target: null })).toBeNull()
  })
})

describe('community join notifications', () => {
  const payload = { communityName: 'Trail Madrid' }

  it('words the three types', () => {
    expect(notificationText({ type: 'COMMUNITY_JOIN_REQUEST', actor: { username: 'ana', fullName: 'Ana' }, payload }).text)
      .toBe('Ana quiere unirse a «Trail Madrid»')
    expect(notificationText({ type: 'COMMUNITY_JOIN_APPROVED', payload }).text).toContain('aceptada')
    expect(notificationText({ type: 'COMMUNITY_JOIN_REJECTED', payload }).text).toContain('no ha sido aceptada')
  })

  it('sends staff to the requests screen and the requester to the community', () => {
    const target = { type: 'COMMUNITY', ref: 'trail-madrid' }
    expect(notificationDestination({ type: 'COMMUNITY_JOIN_REQUEST', target }).to).toBe('/communities/trail-madrid/settings/requests')
    expect(notificationDestination({ type: 'COMMUNITY_JOIN_APPROVED', target }).to).toBe('/communities/trail-madrid')
  })
})

describe('grouped notifications (T40c)', () => {
  const marta = { username: 'marta', fullName: 'Marta' }
  const lucia = { username: 'lucia', fullName: 'Lucía' }
  const group = (type, actorCount, recentActors, payload = {}) => ({ type, actor: recentActors[0], actorCount, recentActors, payload })

  it('one, two and many people', () => {
    expect(notificationText(group('EVENT_JOINED', 1, [ana], { title: 'Pindo' })).text).toBe('Ana Ruiz se ha apuntado a «Pindo»')
    expect(notificationText(group('EVENT_JOINED', 2, [ana, marta], { title: 'Pindo' })).text).toBe('Ana Ruiz y Marta se han apuntado a «Pindo»')
    expect(notificationText(group('EVENT_JOINED', 3, [ana, marta, lucia], { title: 'Pindo' })).text)
      .toBe('Ana Ruiz y 2 personas más se han apuntado a «Pindo»')
    expect(notificationText(group('EVENT_JOINED', 100, [ana, marta, lucia], { title: 'Pindo' })).text)
      .toBe('Ana Ruiz y 99 personas más se han apuntado a «Pindo»')
  })

  it('plural verbs for each groupable type', () => {
    expect(notificationText(group('NEW_FOLLOWER', 5, [ana, marta])).text).toBe('Ana Ruiz y 4 personas más han empezado a seguirte')
    expect(notificationText(group('POST_COMMENT', 2, [ana, marta], { excerpt: 'Genial' }))).toEqual({
      text: 'Ana Ruiz y Marta han comentado tu publicación', detail: 'Genial',
    })
    expect(notificationText(group('COMMUNITY_JOIN_REQUEST', 4, [ana, marta], { communityName: 'Trail' })).text)
      .toBe('Ana Ruiz y 3 personas más quieren unirse a «Trail»')
  })

  it('falls back to the single actor when the server sends no recentActors', () => {
    expect(notificationText({ type: 'NEW_FOLLOWER', actor: ana, actorCount: 3, payload: {} }).text)
      .toBe('Ana Ruiz y 2 personas más han empezado a seguirte')
  })

  it('NEW_FOLLOWER opens the actor profile with one person and the followers list with several', () => {
    const target = { type: 'USER', ref: 'yo' }
    expect(notificationDestination({ type: 'NEW_FOLLOWER', actor: ana, actorCount: 1, target }).to).toBe('/users/ana')
    expect(notificationDestination({ type: 'NEW_FOLLOWER', actor: ana, actorCount: 7, target }).to).toBe('/me/followers')
  })

  it('other groups go to their target', () => {
    expect(notificationDestination({ type: 'EVENT_JOINED', actorCount: 9, target: { type: 'EVENT', ref: 'e-1' } }).to).toBe('/events/e-1')
    expect(notificationDestination({ type: 'POST_COMMENT', actorCount: 9, target: { type: 'POST', ref: 'p-1' } }).to).toBe('/posts/p-1?comments=1')
  })
})

describe('formatAge', () => {
  const now = Date.parse('2026-10-27T12:00:00Z')
  it('is relative for recent ones', () => {
    expect(formatAge('2026-10-27T11:59:50Z', now)).toBe('ahora')
    expect(formatAge('2026-10-27T11:55:00Z', now)).toBe('hace 5 min')
    expect(formatAge('2026-10-27T09:00:00Z', now)).toBe('hace 3 h')
    expect(formatAge('2026-10-25T12:00:00Z', now)).toBe('hace 2 d')
  })
})

describe('like notifications (T55e, D-050)', () => {
  const like = (type, extra = {}) => ({ type, actor: { username: 'ana', fullName: 'Ana' }, actorCount: 1, payload: {}, ...extra })

  it('says who likes the post or the comment, grouped', () => {
    expect(notificationText(like('POST_LIKED', { target: { type: 'POST', ref: 'p1' } })).text).toBe('A Ana le gusta tu publicación')
    expect(notificationText(like('POST_LIKED', { actorCount: 5 })).text).toBe('A Ana y 4 personas más les gusta tu publicación')
    const comment = notificationText(like('COMMENT_LIKED', { payload: { postId: 'p1', excerpt: '¡Qué buena!' } }))
    expect(comment.text).toBe('A Ana le gusta tu comentario')
    expect(comment.detail).toBe('¡Qué buena!')
  })

  it('opens the post, or the comments of the post of the liked comment', () => {
    expect(notificationDestination(like('POST_LIKED', { target: { type: 'POST', ref: 'p1' } }))).toEqual({ to: '/posts/p1' })
    expect(notificationDestination(like('COMMENT_LIKED', { target: { type: 'COMMENT', ref: 'c1' }, payload: { postId: 'p1' } })))
      .toEqual({ to: '/posts/p1?comments=1' })
    expect(notificationDestination(like('COMMENT_LIKED', { target: { type: 'COMMENT', ref: 'c1' }, payload: {} }))).toBeNull()
  })

  it('has a switch label for each type', () => {
    expect(NOTIFICATION_TYPE_LABELS.POST_LIKED).toBeTruthy()
    expect(NOTIFICATION_TYPE_LABELS.COMMENT_LIKED).toBeTruthy()
  })
})


describe('in English (T131)', () => {
  it('composes the texts, plurals and ages in the interface language', () => {
    i18n.changeLanguage('en')
    const like = { type: 'POST_LIKED', actor: { username: 'ana', fullName: 'Ana' }, payload: {} }
    expect(notificationText({ ...like, actorCount: 1 }).text).toBe('Ana likes your post')
    expect(notificationText({ ...like, actorCount: 2 }).text).toBe('Ana and 1 other like your post')
    expect(notificationText({ ...like, actorCount: 5 }).text).toBe('Ana and 4 others like your post')
    expect(notificationText({ type: 'EVENT_UPDATED', payload: { title: 'Trail', changed: ['startsAt', 'city'] } }).text)
      .toBe('«Trail» has changed time and place')
    expect(notificationText({ type: 'UNKNOWN' }).text).toBe('You have a new notification')
    expect(NOTIFICATION_TYPE_LABELS.POST_LIKED).toBe('Someone likes my post')
    const now = Date.parse('2026-10-27T12:00:00Z')
    expect(formatAge('2026-10-27T11:55:00Z', now)).toBe('5 min ago')
    expect(formatAge('2026-10-25T12:00:00Z', now)).toBe('2 d ago')
  })
})
