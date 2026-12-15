// Criterio de T70a (UX-14): todo font-size del CSS usa la escala de 4 tamaños de styles/tokens.css
// (--text-xs, --text-sm, --text-base, --text-2xl), los tamaños de icono (--icon-md, --icon-lg) o inherit.
// Uso: node scripts/check-type-scale.mjs  (se ejecuta dentro de `npm run lint`).
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const src = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'src')
const ALLOWED = new Set([
  'var(--text-xs)',
  'var(--text-sm)',
  'var(--text-base)',
  'var(--text-2xl)',
  'var(--icon-md)',
  'var(--icon-lg)',
  'inherit',
])
const FONT_SIZE = /font-size\s*:\s*([^;}]+)/g

const offenders = []
function walk(dir) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) {
      walk(full)
      continue
    }
    if (!entry.name.endsWith('.css')) continue
    const rel = path.relative(src, full).split(path.sep).join('/')
    fs.readFileSync(full, 'utf8').split('\n').forEach((line, i) => {
      for (const m of line.matchAll(FONT_SIZE)) {
        const value = m[1].replace(/\s*!important\s*$/, '').trim()
        if (!ALLOWED.has(value)) offenders.push(`${rel}:${i + 1}: ${value}`)
      }
    })
  }
}
walk(src)

if (offenders.length) {
  console.error('Tamaños de letra fuera de la escala (usa --text-xs/sm/base/2xl o --icon-md/lg):')
  offenders.forEach((o) => console.error('  ' + o))
  process.exit(1)
}
console.log('check-type-scale: OK')
