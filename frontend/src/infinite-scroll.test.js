// T39 (Yago, 2026-11-05): every paginated list loads more by itself at the end (LoadMore), like the feed. A bare
// «Cargar más» button somewhere else would bring back lists that only grow by tapping.
import fs from 'node:fs'
import path from 'node:path'
import { describe, expect, it } from 'vitest'

function sourceFiles(dir) {
  return fs.readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) return sourceFiles(full)
    return entry.name.endsWith('.jsx') && !entry.name.endsWith('.test.jsx') ? [full] : []
  })
}

describe('paginated lists', () => {
  it('load more through LoadMore, not a bare «Cargar más» button (T39)', () => {
    const offenders = sourceFiles(import.meta.dirname)
      .filter((file) => !file.endsWith(path.join('shared', 'ui', 'LoadMore.jsx')))
      .filter((file) => />\s*Cargar más[^<]*</.test(fs.readFileSync(file, 'utf8')))
      .map((file) => path.relative(import.meta.dirname, file))
    expect(offenders).toEqual([])
  })
})
