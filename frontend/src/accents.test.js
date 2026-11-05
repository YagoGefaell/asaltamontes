// T29ak: los textos de la interfaz van con tilde («conversación», no «conversacion»). Busca en el código, fuera de los
// tests y los comentarios, las palabras que más se han escapado sin ella.
import fs from 'node:fs'
import path from 'node:path'
import { describe, expect, it } from 'vitest'

const WITHOUT_ACCENT = [
  'conversacion', 'publicacion', 'informacion', 'notificacion', 'ubicacion', 'sesion', 'descripcion', 'moderacion',
  'invitacion', 'verificacion', 'aqui', 'todavia', 'tambien', 'ademas', 'despues', 'telefono', 'contrasena', 'codigo',
  'numero', 'pagina', 'valido', 'valida', 'electronico', 'minimo', 'maximo', 'ningun', 'podras', 'ultimo', 'ultima',
]
const PATTERN = new RegExp(`\\b(${WITHOUT_ACCENT.join('|')})\\b`, 'i')

function sourceFiles(dir) {
  return fs.readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) return sourceFiles(full)
    return /\.(jsx?)$/.test(entry.name) && !/\.test\.jsx?$/.test(entry.name) ? [full] : []
  })
}

/** Text inside string literals (quotes or template) and JSX text, ignoring comments and import lines. */
function userFacingText(code) {
  const withoutComments = code.replace(/\/\*[\s\S]*?\*\//g, '').replace(/^\s*\/\/.*$/gm, '').replace(/^import .*$/gm, '')
  const strings = [...withoutComments.matchAll(/(["'`])((?:\\.|(?!\1)[^\\\n])*)\1/g)].map((m) => m[2])
  const jsxText = [...withoutComments.matchAll(/>([^<>{}\n]+)</g)].map((m) => m[1])
  return [...strings, ...jsxText]
}

describe('UI texts', () => {
  it('carry their accents (T29ak)', () => {
    const bad = sourceFiles(import.meta.dirname)
      .flatMap((file) => userFacingText(fs.readFileSync(file, 'utf8'))
        .filter((text) => PATTERN.test(text))
        .map((text) => `${path.relative(import.meta.dirname, file)}: ${text}`))
    expect(bad).toEqual([])
  })
})
