import { describe, expect, it } from 'vitest'
import { dropBreadcrumb, scrubEvent } from './scrubber.js'

// An event as the browser SDK would build it, loaded with everything that must not leave
const ORIGIN = 'https://asaltamontes.example'
const loadedEvent = () => ({
  event_id: 'abc',
  release: 'v1.2.3',
  environment: 'production',
  message: 'Non-Error promise rejection captured with value: lucia@example.com',
  logentry: { message: 'x' },
  transaction: '/users/lucia_trail',
  server_name: 'host',
  user: { id: '42', email: 'lucia@example.com', username: 'lucia_trail', ip_address: '1.2.3.4' },
  request: {
    url: 'https://asaltamontes.example/users/lucia_trail?e=1&s=sig',
    query_string: 'e=1&s=sig',
    headers: { Authorization: 'Bearer secret', Cookie: 'refresh=abc', Referer: 'https://x/communities/mi-slug' },
    cookies: { refresh: 'abc' },
    data: '{"password":"hunter2"}',
    method: 'POST',
  },
  extra: { body: 'hello Lucia', __serialized__: { email: 'lucia@example.com' } },
  tags: { username: 'lucia_trail' },
  contexts: { react: { componentStack: 'in Profile' }, culture: { locale: 'es-ES' } },
  breadcrumbs: [
    { category: 'ui.click', message: 'button.send "Hola Lucia"' },
    { category: 'fetch', data: { url: '/api/users/lucia_trail?x=1' } },
  ],
  exception: {
    values: [{
      type: 'TypeError',
      value: 'Cannot read properties of undefined (reading "lucia@example.com")',
      mechanism: { type: 'onerror', handled: false, data: { function: 'x', message: 'lucia' } },
      stacktrace: {
        frames: [{
          filename: 'https://asaltamontes.example/assets/index-abc.js?e=1&s=sig#frag',
          abs_path: 'https://asaltamontes.example/assets/index-abc.js?token=t',
          function: 'render',
          lineno: 1,
          colno: 2,
          vars: { a: 'lucia@example.com' },
        }],
      },
    }],
  },
})

describe('scrubEvent', () => {
  it('keeps only the technical data of the error', () => {
    const clean = scrubEvent(loadedEvent(), null, ORIGIN)
    expect(clean.release).toBe('v1.2.3')
    expect(clean.environment).toBe('production')
    expect(clean.exception.values[0].type).toBe('TypeError')
    expect(clean.exception.values[0].stacktrace.frames[0]).toMatchObject({ function: 'render', lineno: 1, colno: 2 })
    expect(clean.exception.values[0].mechanism).toEqual({ type: 'onerror', handled: false })
  })

  it('removes user, request, extras, tags, contexts, breadcrumbs, message and transaction', () => {
    const clean = scrubEvent(loadedEvent(), null, ORIGIN)
    for (const key of ['user', 'request', 'extra', 'tags', 'breadcrumbs', 'message', 'logentry', 'transaction', 'server_name']) {
      expect(clean[key], key).toBeUndefined()
    }
    expect(clean.contexts).toEqual({})
  })

  it('drops the text of the exception and the query and hash of the stack URLs', () => {
    const clean = scrubEvent(loadedEvent(), null, ORIGIN)
    const frame = clean.exception.values[0].stacktrace.frames[0]
    expect(clean.exception.values[0].value).toBeUndefined()
    expect(frame.filename).toBe('https://asaltamontes.example/assets/index-abc.js')
    expect(frame.abs_path).toBe('https://asaltamontes.example/assets/index-abc.js')
    expect(frame.vars).toBeUndefined()
  })

  it('leaves no trace of the personal data anywhere in the serialized event', () => {
    const json = JSON.stringify(scrubEvent(loadedEvent(), null, ORIGIN))
    for (const secret of ['lucia', 'hunter2', 'Bearer', 'refresh=', 'sig', '1.2.3.4', 'mi-slug']) {
      expect(json, secret).not.toContain(secret)
    }
  })

  it('redacts file names that are not our bundles and drops errors with no frame of ours', () => {
    const ext = { exception: { values: [{ type: 'Error', stacktrace: { frames: [
      { filename: 'chrome-extension://abcdef/content.js' }, { filename: `${ORIGIN}/users/lucia_trail`, abs_path: `${ORIGIN}/users/lucia_trail` },
    ] } }] } }
    expect(scrubEvent(ext, null, ORIGIN)).toBeNull()
    const mixed = loadedEvent()
    mixed.exception.values[0].stacktrace.frames.push({ filename: `${ORIGIN}/communities/mi-slug` })
    const frames = scrubEvent(mixed, null, ORIGIN).exception.values[0].stacktrace.frames
    expect(frames[1].filename).toBe('<redacted>')
    expect(JSON.stringify(frames)).not.toMatch(/communities|lucia/)
  })

  it('tolerates events without exception or stack', () => {
    expect(scrubEvent({ message: 'x' })).toEqual({ contexts: {} })
    expect(scrubEvent({ exception: { values: [{ type: 'Error' }] } }).exception.values[0].type).toBe('Error')
    expect(scrubEvent(null)).toBeNull()
  })
})

describe('dropBreadcrumb', () => {
  it('discards every breadcrumb, a click one included', () => {
    expect(dropBreadcrumb({ category: 'ui.click', message: 'div > button "Enviar a Lucia"' })).toBeNull()
    expect(dropBreadcrumb({ category: 'fetch', data: { url: '/api/users/lucia_trail?x=1' } })).toBeNull()
  })
})
