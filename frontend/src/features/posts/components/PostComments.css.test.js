import fs from 'node:fs'
import path from 'node:path'
import { describe, expect, it } from 'vitest'

const css = fs.readFileSync(path.join(import.meta.dirname, 'PostComments.css'), 'utf8')
const rule = (selector) => css.match(new RegExp(`${selector.replace('.', '\\.')}\\s*\\{([^}]*)\\}`))?.[1] ?? ''

// T29ai: the list scrolls (overflow-y), so anything that overhangs it makes it scroll sideways and
// the avatars appear cut at the left. jsdom has no layout: the cause is guarded in the CSS itself.
describe('PostComments.css', () => {
  it('the list never scrolls sideways', () => {
    expect(rule('.post-comments__scroll')).toMatch(/overflow-x:\s*hidden/)
  })

  it('the heart does not overhang the right edge with a negative margin', () => {
    expect(rule('.post-comment__like')).toMatch(/margin:/)
    expect(rule('.post-comment__like')).not.toMatch(/margin:\s*\S+\s+calc\([^)]*\* -1\)/)
  })
})
