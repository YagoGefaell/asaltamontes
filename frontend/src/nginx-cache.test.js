// T36x (Yago, 2026-11-05): the post photos stay one hour in the browser of whoever loaded them (private), instead of
// 5 minutes, so scrolling back does not ask nginx and the backend again. Never immutable nor public: they are signed.
import fs from 'node:fs'
import path from 'node:path'
import { describe, expect, it } from 'vitest'

const conf = fs.readFileSync(path.join(import.meta.dirname, '../nginx.conf'), 'utf8')

describe('nginx cache of images', () => {
  it('keeps post photos one hour, private', () => {
    const block = conf.slice(conf.indexOf('location /media/post-image/'), conf.indexOf('location = /_media_auth'))
    expect(block).toContain('add_header Cache-Control "private, max-age=3600" always;')
    expect(block).not.toMatch(/immutable|public/)
  })
})

describe('nginx cache of the service worker scripts', () => {
  it('serves push-sw.js (T42c) like sw.js: revalidated and as JavaScript', () => {
    const start = conf.indexOf('location = /push-sw.js')
    expect(start).toBeGreaterThan(-1)
    const block = conf.slice(start, conf.indexOf('try_files', start))
    expect(block).toContain('default_type application/javascript;')
    expect(block).toContain('add_header Cache-Control "no-cache" always;')
    expect(conf.slice(start, start + 600)).toContain('try_files $uri =404;')
  })
})

describe('nginx and source maps (T27c)', () => {
  it('answers 404 to any .map file, before the /assets/ and /media/ locations', () => {
    const start = conf.indexOf('location ~ \\.map$')
    expect(start).toBeGreaterThan(-1)
    expect(conf.slice(start, start + 80)).toContain('return 404;')
    expect(start).toBeLessThan(conf.indexOf('location /assets/'))
  })
})
