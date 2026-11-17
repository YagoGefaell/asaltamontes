// @vitest-environment node
// T26b: red de seguridad del service worker. Falla si alguien añade caché de respuestas o deja de excluir
// /api, /auth, /ws-asaltamontes, /actuator y /media (URLs firmadas de fotos, T23d1).
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import process from 'node:process'
import { build } from 'vite'
import { afterAll, describe, expect, it } from 'vitest'
import { NEVER_CACHED, pwaOptions } from '../pwa.config.js'

const root = path.resolve(import.meta.dirname, '..')

describe('pwaOptions', () => {
  const options = pwaOptions({})

  it('has no runtime caching and asks before updating', () => {
    expect(options.workbox).not.toHaveProperty('runtimeCaching')
    expect(options.workbox.cleanupOutdatedCaches).toBe(true)
    expect(options.registerType).toBe('prompt')
    expect(options.workbox).not.toHaveProperty('skipWaiting')
    expect(options.workbox).not.toHaveProperty('clientsClaim')
  })

  it('imports the Web Push handlers (T42c) and keeps them out of the precache', () => {
    expect(options.workbox.importScripts).toEqual(['push-sw.js'])
    expect(options.workbox.globIgnores).toEqual(['push-sw.js'])
  })

  it('only precaches static shell files', () => {
    expect(options.workbox.globPatterns).toEqual(['**/*.{js,css,html,svg,png,woff2}'])
  })

  it.each([
    '/api/posts',
    '/auth/refresh',
    '/ws-asaltamontes/info',
    '/actuator/health',
    '/media/post-image/abc.jpg',
    '/media/post-image/abc.jpg?e=1&s=sig',
    '/media/avatar/abc.jpg',
  ])('never serves the app shell for %s', (url) => {
    expect(options.workbox.navigateFallbackDenylist.some((re) => re.test(url))).toBe(true)
  })

  it.each(['/', '/events', '/communities/montana', '/messages'])('keeps the shell for the route %s', (url) => {
    expect(NEVER_CACHED.some((re) => re.test(url))).toBe(false)
  })

  it('can be disabled and turned into a kill switch from the environment', () => {
    expect(pwaOptions({ VITE_PWA_DISABLED: 'true' }).disable).toBe(true)
    expect(options.disable).toBe(false)
    expect(pwaOptions({ VITE_PWA_KILL_SWITCH: 'true' }).selfDestroying).toBe(true)
    expect(options.selfDestroying).toBe(false)
    // kill switch wins over disabled
    const both = pwaOptions({ VITE_PWA_DISABLED: 'true', VITE_PWA_KILL_SWITCH: 'true' })
    expect(both.disable).toBe(false)
    expect(both.selfDestroying).toBe(true)
  })
})

describe('production build', () => {
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'pwa-test-'))
  afterAll(() => fs.rmSync(tmp, { recursive: true, force: true }))

  async function buildTo(dir, env = {}) {
    const old = { ...process.env }
    Object.assign(process.env, { NODE_ENV: 'production' }, env)
    try {
      await build({ root, mode: 'production', logLevel: 'silent', build: { outDir: dir, emptyOutDir: true } })
    } finally {
      for (const k of ['NODE_ENV', ...Object.keys(env)]) {
        if (k in old) process.env[k] = old[k]
        else delete process.env[k]
      }
    }
  }

  it('emits a sw.js that only precaches and routes navigations, never caching responses', async () => {
    const dir = path.join(tmp, 'on')
    await buildTo(dir)
    const sw = fs.readFileSync(path.join(dir, 'sw.js'), 'utf8')

    // the only route is the navigation fallback; no handler for fetch requests of data
    expect(sw.match(/registerRoute\(/g)).toHaveLength(1)
    expect(sw).toContain('NavigationRoute')
    for (const strategy of ['NetworkFirst', 'StaleWhileRevalidate', 'CacheFirst', 'NetworkOnly', 'ExpirationPlugin']) {
      expect(sw).not.toContain(strategy)
    }
    // T42c: push and notificationclick live in an imported script; the worker itself has no fetch handler of its own
    expect(sw).toMatch(/importScripts\(["']push-sw\.js["']\)/)
    expect(sw).not.toContain('addEventListener("fetch"')
    expect(fs.existsSync(path.join(dir, 'push-sw.js'))).toBe(true)
    const pushScript = fs.readFileSync(path.join(dir, 'push-sw.js'), 'utf8')
    expect(pushScript).toContain("addEventListener('push'")
    expect(pushScript).toContain("addEventListener('notificationclick'")
    expect(pushScript).not.toMatch(/\b(fetch|caches)\b/)
    // denylist emitted for the sensitive paths
    for (const p of ['api', 'auth', 'ws-asaltamontes', 'actuator', 'media']) {
      expect(sw).toContain(`/^\\/${p}`)
    }
    // precache manifest: static shell only
    const urls = [...sw.matchAll(/url:"([^"]+)"/g)].map((m) => m[1])
    expect(urls.length).toBeGreaterThan(5)
    expect(urls).toContain('index.html')
    for (const u of urls) {
      expect(u).not.toBe('push-sw.js')
      expect(u).toMatch(/\.(js|css|html|svg|png|woff2)$/)
      expect(u).not.toMatch(/^(api|auth|media|actuator|ws-asaltamontes)\b/)
    }
  }, 120_000)

  it('emits no sw.js with VITE_PWA_DISABLED=true', async () => {
    const dir = path.join(tmp, 'off')
    await buildTo(dir, { VITE_PWA_DISABLED: 'true' })
    expect(fs.existsSync(path.join(dir, 'index.html'))).toBe(true)
    expect(fs.existsSync(path.join(dir, 'sw.js'))).toBe(false)
  }, 120_000)
})
