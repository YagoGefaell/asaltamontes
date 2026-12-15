// T70d (UX-20): contraste WCAG AA de los pares de tokens texto/fondo, en claro y en oscuro.
// Lee los valores reales de global.css y tokens.css, así que un cambio de color que rompa AA falla aquí.
import fs from 'node:fs'
import path from 'node:path'
import { describe, expect, it } from 'vitest'

const dir = path.dirname(new URL(import.meta.url).pathname)
const css = ['global.css', 'tokens.css'].map((f) => fs.readFileSync(path.join(dir, f), 'utf8')).join('\n')

// Declaraciones de :root fuera y dentro de @media (prefers-color-scheme: dark)
function readTokens() {
  const light = {}
  const dark = {}
  const darkBlocks = []
  const media = /@media\s*\(prefers-color-scheme:\s*dark\)\s*\{\s*:root\s*\{([^}]*)\}\s*\}/g
  for (const m of css.matchAll(media)) darkBlocks.push(m[1])
  const withoutDark = css.replace(media, '')
  const decl = /(--[\w-]+)\s*:\s*([^;]+);/g
  for (const block of withoutDark.matchAll(/:root\s*\{([^}]*)\}/g)) {
    for (const [, name, value] of block[1].matchAll(decl)) light[name] = value.trim()
  }
  for (const block of darkBlocks) {
    for (const [, name, value] of block.matchAll(decl)) dark[name] = value.trim()
  }
  return { light, dark: { ...light, ...dark } }
}

function resolve(tokens, name, depth = 0) {
  const value = tokens[name]
  if (value === undefined) throw new Error(`token ${name} no definido`)
  const ref = value.match(/^var\((--[\w-]+)\)$/)
  if (ref && depth < 10) return resolve(tokens, ref[1], depth + 1)
  return value
}

function luminance(hex) {
  let h = hex.replace('#', '')
  if (h.length === 3) h = [...h].map((c) => c + c).join('')
  const [r, g, b] = [0, 2, 4].map((i) => parseInt(h.slice(i, i + 2), 16) / 255)
    .map((c) => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4))
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

function contrast(a, b) {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x)
  return (hi + 0.05) / (lo + 0.05)
}

// Texto normal (< 24 px, o < 18,66 px en negrita): 4,5:1
const PAGE_BACKGROUNDS = ['--background', '--surface', '--background-alt', '--surface-2', '--input-bg']
const TEXT_PAIRS = [
  ...['--text-color', '--text-muted', '--text-soft'].flatMap((fg) => PAGE_BACKGROUNDS.map((bg) => [fg, bg])),
  // Enlaces y botones de texto en turquesa
  ['--primary', '--background'],
  ['--primary', '--surface'],
  // Texto blanco sobre relleno turquesa (botones, chips, burbujas, avatar)
  ['--on-action', '--action'],
  ['--on-primary', '--action'],
  ['--on-action', '--action-pressed'],
  ['--on-primary', '--pressed-color'],
  ['--action-text', '--action-soft'],
  ['--time-text', '--background'],
  ['--time-text', '--surface'],
  ['--on-time', '--time'],
  ['--on-secondary', '--secondary'],
  ['--on-accent', '--accent'],
  ['--on-highlight', '--highlight-soft'],
  // Estados: «Cerrar sesión», errores de formulario, borrar
  ['--error', '--background'],
  ['--error', '--surface'],
  ['--error-text', '--surface'],
  ['--error-text', '--error-bg'],
  ['--danger', '--surface'],
  ['--danger', '--danger-soft'],
  ['--on-error', '--danger-fill'],
  ['--warning-text', '--warning-bg'],
]

const tokens = readTokens()

describe.each(['light', 'dark'])('contraste AA en modo %s', (mode) => {
  it.each(TEXT_PAIRS)('%s sobre %s ≥ 4,5:1', (fg, bg) => {
    const ratio = contrast(resolve(tokens[mode], fg), resolve(tokens[mode], bg))
    expect(ratio, `${fg} sobre ${bg}: ${ratio.toFixed(2)}:1`).toBeGreaterThanOrEqual(4.5)
  })
})

// El texto blanco nunca va sobre --primary (#178B9F da 4,0:1): los rellenos con texto usan --action (DESIGN §2 bis)
describe('rellenos con texto blanco', () => {
  const srcDir = path.join(dir, '..')
  const files = []
  const walk = (d) => {
    for (const e of fs.readdirSync(d, { withFileTypes: true })) {
      const full = path.join(d, e.name)
      if (e.isDirectory()) walk(full)
      else if (e.name.endsWith('.css')) files.push(full)
    }
  }
  walk(srcDir)

  it('ningún bloque CSS pone --on-primary/--on-action sobre --primary o --primary-light', () => {
    const offenders = []
    for (const file of files) {
      const text = fs.readFileSync(file, 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
      for (const [block] of text.matchAll(/[^{}]*\{[^{}]*\}/g)) {
        const body = block.slice(block.indexOf('{'))
        const whiteText = /(^|[\s;{])color\s*:\s*var\(--on-(primary|action)\)/.test(body)
        const turquoiseFill = /background(-color)?\s*:[^;]*var\(--primary(-light)?\)/.test(body)
        if (whiteText && turquoiseFill) {
          offenders.push(`${path.relative(srcDir, file)}: ${block.slice(0, block.indexOf('{')).trim()}`)
        }
      }
    }
    expect(offenders).toEqual([])
  })
})

// Los esqueletos de carga se distinguen del fondo también en oscuro (en #467 eran casi negro sobre negro)
describe('esqueletos de carga', () => {
  it.each(['--background', '--surface'])('en oscuro, --skeleton-base se distingue de %s', (bg) => {
    const ratio = contrast(resolve(tokens.dark, '--skeleton-base'), resolve(tokens.dark, bg))
    expect(ratio).toBeGreaterThanOrEqual(1.1)
  })
})
