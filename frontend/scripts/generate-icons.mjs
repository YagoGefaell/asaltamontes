// T26a: genera los iconos de la PWA a partir del logo (src/assets/logo01.png, D-015).
// Uso: npm run icons  (el resultado se versiona en public/; solo hay que repetirlo si cambia el logo).
// PROVISIONAL: se parte del logo actual; sustituir cuando haya logo vectorial definitivo.
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import sharp from 'sharp'

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '..')
const logo = path.join(root, 'src/assets/logo01.png')
const out = (name) => path.join(root, 'public', name)
const WHITE = { r: 255, g: 255, b: 255, alpha: 1 } // = --surface
const NONE = { r: 0, g: 0, b: 0, alpha: 0 }

// Logo centrado ocupando `ratio` del lado, sobre `background`.
async function icon(size, ratio, background, file) {
  const inner = Math.round(size * ratio)
  const mark = await sharp(logo).resize(inner, inner, { fit: 'contain', background: NONE }).toBuffer()
  await sharp({ create: { width: size, height: size, channels: 4, background } })
    .composite([{ input: mark }])
    .png()
    .toFile(out(file))
}

await icon(192, 0.92, NONE, 'icon-192.png')
await icon(512, 0.92, NONE, 'icon-512.png')
// Maskable: fondo opaco y contenido dentro del 80 % central (zona segura); se usa 70 %
await icon(512, 0.7, WHITE, 'icon-maskable-512.png')
// iOS no admite transparencia (la rellena de negro): fondo blanco
await icon(180, 0.84, WHITE, 'apple-touch-icon.png')
await icon(64, 0.97, NONE, 'favicon.png')
console.log('icons written to public/')
