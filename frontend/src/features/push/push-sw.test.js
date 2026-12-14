// @vitest-environment node
// T42c: los manejadores de push y de clic del service worker (public/push-sw.js), ejecutados con un `self` de mentira.
import fs from 'node:fs'
import path from 'node:path'
import vm from 'node:vm'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const source = fs.readFileSync(path.resolve(import.meta.dirname, '../../../public/push-sw.js'), 'utf8')
const ORIGIN = 'https://app.test'

let listeners
let shown
let windows
let opened
let nav
// T80c: Notification.maxActions (undefined = no buttons, as in Safari on iPhone)
let maxActions

function load() {
  listeners = {}
  shown = []
  opened = []
  const self = {
    location: { origin: ORIGIN },
    navigator: nav,
    addEventListener: (type, fn) => { listeners[type] = fn },
    registration: {
      showNotification: vi.fn(async (title, options) => { shown.push({ title, options }) }),
      pushManager: { subscribe: vi.fn(async (options) => ({ endpoint: 'https://push.test/new', options })) },
    },
    clients: {
      matchAll: vi.fn(async () => windows),
      openWindow: vi.fn(async (url) => { opened.push(url) }),
    },
    Notification: { maxActions },
  }
  vm.runInNewContext(source, { self, URL, Promise })
  return self
}

/** Fires a push with the given payload (an object, or a raw string that is not JSON). */
async function push(payload) {
  let pending
  const data = payload === undefined
    ? null
    : { json: () => (typeof payload === 'string' ? JSON.parse(payload) : payload) }
  listeners.push({ data, waitUntil: (p) => { pending = p } })
  await pending
}

async function click(url, { noData = false } = {}) {
  let pending
  const notification = { close: vi.fn(), data: noData ? undefined : { url } }
  listeners.notificationclick({ notification, waitUntil: (p) => { pending = p } })
  await pending
  return notification
}

function window_(url, { focused = false } = {}) {
  return { url, focused, focus: vi.fn().mockResolvedValue(undefined), postMessage: vi.fn() }
}

beforeEach(() => {
  windows = []
  nav = {}
  maxActions = undefined
  load()
})

describe('push', () => {
  it('shows the title and body, groups by tag and replaces the previous notice of that tag', async () => {
    await push({ title: 'Ana', body: 'Hola, ¿quedamos?', url: '/messages?conversation=abc', tag: 'conversation:abc', kind: 'message', type: null })

    expect(shown).toHaveLength(1)
    expect(shown[0].title).toBe('Ana')
    expect(shown[0].options).toMatchObject({
      body: 'Hola, ¿quedamos?',
      tag: 'conversation:abc',
      renotify: true,
      data: { url: '/messages?conversation=abc' },
    })
  })

  it('always shows something, even with an empty or broken payload (Safari revokes silent pushes)', async () => {
    await push(undefined)
    await push('not json')
    await push({ title: 42, body: { x: 1 } })

    expect(shown).toHaveLength(3)
    for (const notice of shown) {
      expect(notice.title).toBe('Asaltamontes')
      expect(notice.options.body).toBe('')
      expect(notice.options).not.toHaveProperty('tag')
      expect(notice.options.data.url).toBe('/home')
    }
  })

  it('never keeps a destination outside the app', async () => {
    for (const url of ['https://evil.example/phish', '//evil.example', 'javascript:alert(1)', '/api/users/me']) {
      await push({ title: 'x', url })
    }

    expect(shown.map((s) => s.options.data.url)).toEqual(['/home', '/home', '/home', '/home'])
  })
})

describe('notificationclick', () => {
  it('closes the notice and opens the route in a new window when the app is not open', async () => {
    const notification = await click('/messages?conversation=abc')

    expect(notification.close).toHaveBeenCalled()
    expect(opened).toEqual(['/messages?conversation=abc'])
  })

  it('focuses an open window of the app and asks it to navigate, without opening another', async () => {
    const open = window_(`${ORIGIN}/events`)
    windows = [window_('https://other.example/'), open]

    await click('/notifications')

    expect(open.focus).toHaveBeenCalled()
    expect(open.postMessage).toHaveBeenCalledWith({ type: 'asaltamontes:navigate', url: '/notifications' })
    expect(opened).toEqual([])
  })

  it('prefers the window that has the focus', async () => {
    const background = window_(`${ORIGIN}/home`)
    const front = window_(`${ORIGIN}/search`, { focused: true })
    windows = [background, front]

    await click('/home')

    expect(front.postMessage).toHaveBeenCalled()
    expect(background.postMessage).not.toHaveBeenCalled()
  })

  it('navigates even if the browser refuses to focus the window', async () => {
    const open = window_(`${ORIGIN}/home`)
    open.focus.mockRejectedValue(new Error('no'))
    windows = [open]

    await click('/notifications')

    expect(open.postMessage).toHaveBeenCalled()
  })

  it.each([
    ['another origin', 'https://evil.example/x'],
    ['a protocol-relative URL', '//evil.example/x'],
    ['a backslash trick', '/\\evil.example'],
    ['a script URL', 'javascript:alert(1)'],
    ['a server route', '/api/push/devices'],
    ['a relative path', 'messages'],
    ['control characters', '/home\r\nX: y'],
  ])('falls back to the start screen for %s', async (_name, url) => {
    await click(url)

    expect(opened).toEqual(['/home'])
  })

  it('falls back to the start screen when the notification carries no data', async () => {
    await click(undefined, { noData: true })

    expect(opened).toEqual(['/home'])
  })

  // T49b: the badge of the app icon travels in the payload
  it('sets the badge of the icon to the total of the payload, along with the notice', async () => {
    nav.setAppBadge = vi.fn().mockResolvedValue(undefined)
    nav.clearAppBadge = vi.fn().mockResolvedValue(undefined)

    await push({ title: 'Ana', body: 'Hola', badge: 3 })

    expect(nav.setAppBadge).toHaveBeenCalledWith(3)
    expect(nav.clearAppBadge).not.toHaveBeenCalled()
    expect(shown).toHaveLength(1)
  })

  it('clears the badge when the total is 0', async () => {
    nav.setAppBadge = vi.fn().mockResolvedValue(undefined)
    nav.clearAppBadge = vi.fn().mockResolvedValue(undefined)

    await push({ title: 'Ana', badge: 0 })

    expect(nav.clearAppBadge).toHaveBeenCalled()
    expect(nav.setAppBadge).not.toHaveBeenCalled()
  })

  it('leaves the badge alone without a number, and with garbage', async () => {
    nav.setAppBadge = vi.fn()
    nav.clearAppBadge = vi.fn()

    for (const badge of [undefined, null, '3', -1, Number.NaN, { n: 1 }]) await push({ title: 'x', badge })

    expect(nav.setAppBadge).not.toHaveBeenCalled()
    expect(nav.clearAppBadge).not.toHaveBeenCalled()
    expect(shown).toHaveLength(6)
  })

  it('shows the notice without errors where there is no Badging API, or it fails', async () => {
    await push({ title: 'Ana', badge: 3 })
    nav.setAppBadge = vi.fn().mockRejectedValue(new Error('denied'))
    await push({ title: 'Bea', badge: 2 })
    nav.setAppBadge = vi.fn(() => { throw new Error('boom') })
    await push({ title: 'Cris', badge: 1 })

    expect(shown.map((s) => s.title)).toEqual(['Ana', 'Bea', 'Cris'])
  })
})

describe('ping (T49c2)', () => {
  it('answers on the port the page sent, with its version', () => {
    const port = { postMessage: vi.fn() }

    listeners.message({ data: { type: 'asaltamontes:push-sw-ping' }, ports: [port] })

    expect(port.postMessage).toHaveBeenCalledWith({ type: 'asaltamontes:push-sw-ping', version: 1 })
  })

  it('ignores other messages and pings without a port', () => {
    const port = { postMessage: vi.fn() }
    listeners.message({ data: { type: 'SKIP_WAITING' }, ports: [port] })
    listeners.message({ data: null, ports: [port] })
    expect(() => listeners.message({ data: { type: 'asaltamontes:push-sw-ping' }, ports: [] })).not.toThrow()
    expect(port.postMessage).not.toHaveBeenCalled()
  })
})

describe('pushsubscriptionchange (T49c2)', () => {
  async function change(event) {
    let pending
    listeners.pushsubscriptionchange({ ...event, waitUntil: (p) => { pending = p } })
    await pending
  }

  it('subscribes again with the same server key and tells the app windows', async () => {
    const self = load()
    const ours = window_(`${ORIGIN}/home`)
    const foreign = window_('https://other.test/')
    windows = [ours, foreign]
    const key = new Uint8Array([4, 1, 2]).buffer

    await change({ oldSubscription: { options: { applicationServerKey: key } }, newSubscription: null })

    expect(self.registration.pushManager.subscribe).toHaveBeenCalledWith({ userVisibleOnly: true, applicationServerKey: key })
    expect(ours.postMessage).toHaveBeenCalledWith({ type: 'asaltamontes:subscription-changed' })
    expect(foreign.postMessage).not.toHaveBeenCalled()
  })

  it('keeps the subscription the browser already made', async () => {
    const self = load()
    const ours = window_(`${ORIGIN}/home`)
    windows = [ours]

    await change({ oldSubscription: null, newSubscription: { endpoint: 'https://push.test/x' } })

    expect(self.registration.pushManager.subscribe).not.toHaveBeenCalled()
    expect(ours.postMessage).toHaveBeenCalledWith({ type: 'asaltamontes:subscription-changed' })
  })

  it('still tells the windows when it cannot subscribe again', async () => {
    const self = load()
    self.registration.pushManager.subscribe.mockRejectedValue(new Error('denied'))
    const ours = window_(`${ORIGIN}/home`)
    windows = [ours]

    await change({ oldSubscription: { options: { applicationServerKey: new ArrayBuffer(1) } } })

    expect(ours.postMessage).toHaveBeenCalled()
  })
})

describe('buttons (T80c)', () => {
  const reminder = {
    title: 'Martes',
    url: '/events/e1?week=ask',
    actions: [
      { action: 'skip-week', title: 'Esta semana no puedo', url: '/events/e1?week=skip' },
      { action: 'delete-account', title: 'Borrar', url: '/settings' },
    ],
  }

  async function clickAction(notice, action) {
    let pending
    const notification = { close: vi.fn(), data: notice.options.data }
    listeners.notificationclick({ notification, action, waitUntil: (p) => { pending = p } })
    await pending
  }

  it('shows only the known buttons, where the system has them', async () => {
    maxActions = 2
    load()
    await push(reminder)

    expect(shown[0].options.actions).toEqual([{ action: 'skip-week', title: 'Esta semana no puedo' }])
    expect(shown[0].options.data).toEqual({ url: '/events/e1?week=ask', actions: { 'skip-week': '/events/e1?week=skip' } })
  })

  function askAction(path) {
    const port = { postMessage: vi.fn() }
    listeners.message({ data: { type: 'asaltamontes:push-action', path }, ports: [port] })
    return port.postMessage.mock.calls[0][0].used
  }

  it('without buttons (Safari on iPhone) the tap opens the route at hand, and no button is remembered', async () => {
    await push(reminder)
    expect(shown[0].options).not.toHaveProperty('actions')

    await clickAction(shown[0], '')
    expect(opened).toEqual(['/events/e1?week=ask'])
    expect(askAction('/events/e1?week=ask')).toBe(false)
  })

  it('«Esta semana no puedo» opens its route and the page is told so once', async () => {
    maxActions = 2
    load()
    await push(reminder)
    expect(askAction('/events/e1?week=skip')).toBe(false) // a pasted link, before any button

    await clickAction(shown[0], 'skip-week')
    expect(opened).toEqual(['/events/e1?week=skip'])
    expect(askAction('/events/e2?week=skip')).toBe(false)
    expect(askAction('/events/e1?week=skip')).toBe(true)
    expect(askAction('/events/e1?week=skip')).toBe(false)
  })

  it('never keeps a button route outside the app', async () => {
    maxActions = 2
    load()
    await push({ title: 'x', actions: [{ action: 'skip-week', title: 'Esta semana no puedo', url: 'https://evil.example' }] })
    expect(shown[0].options.data.actions['skip-week']).toBe('/home')
  })
})
