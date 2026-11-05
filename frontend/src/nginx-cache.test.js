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
