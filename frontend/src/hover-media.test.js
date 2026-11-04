// T29z: en táctil una fila no puede quedarse resaltada al hacer scroll, así que todo :hover va dentro de
// @media (hover: hover) (DESIGN.md «Táctil y accesibilidad»).
import fs from 'node:fs'
import path from 'node:path'
import { describe, expect, it } from 'vitest'

function cssFiles(dir) {
  return fs.readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) return cssFiles(full)
    return entry.name.endsWith('.css') ? [full] : []
  })
}

/** Returns the selectors with :hover that are not inside a (hover: hover) media block. */
function unguardedHovers(css) {
  const text = css.replace(/\/\*[\s\S]*?\*\//g, '')
  const stack = []
  const bad = []
  let start = 0
  for (let i = 0; i < text.length; i += 1) {
    if (text[i] === '{') {
      const head = text.slice(start, i).trim()
      stack.push(head)
      if (head.includes(':hover') && !stack.some((h) => /^@media[^{]*\(hover:\s*hover\)/.test(h))) bad.push(head)
      start = i + 1
    } else if (text[i] === '}') {
      stack.pop()
      start = i + 1
    } else if (text[i] === ';') {
      start = i + 1
    }
  }
  return bad
}

describe('CSS :hover', () => {
  it('is always inside @media (hover: hover)', () => {
    const offenders = cssFiles(import.meta.dirname).flatMap((file) =>
      unguardedHovers(fs.readFileSync(file, 'utf8')).map((sel) => `${path.relative(import.meta.dirname, file)}: ${sel}`))
    expect(offenders).toEqual([])
  })

  it('detects an unguarded rule', () => {
    expect(unguardedHovers('.a:hover { color: red; }')).toHaveLength(1)
    expect(unguardedHovers('@media (hover: hover) { .a:hover { color: red; } }')).toHaveLength(0)
  })
})
