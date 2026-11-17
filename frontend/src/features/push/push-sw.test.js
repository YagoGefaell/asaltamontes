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

function load() {
  listeners = {}
  shown = []
  opened = []
  const self = {
    location: { origin: ORIGIN },
    addEventListener: (type, fn) => { listeners[type] = fn },
    registration: { showNotification: vi.fn(async (title, options) => { shown.push({ title, options }) }) },
    clients: {
      matchAll: vi.fn(async () => windows),
      openWindow: vi.fn(async (url) => { opened.push(url) }),
    },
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
})
