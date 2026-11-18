// T26a: el manifest, los iconos y las meta tags de index.html son coherentes.
import fs from 'node:fs'
import path from 'node:path'
import { describe, expect, it } from 'vitest'

const root = path.resolve(import.meta.dirname, '..')
const manifest = JSON.parse(fs.readFileSync(path.join(root, 'public/manifest.webmanifest'), 'utf8'))
const html = fs.readFileSync(path.join(root, 'index.html'), 'utf8')

function pngSize(file) {
  const buf = fs.readFileSync(file)
  return `${buf.readUInt32BE(16)}x${buf.readUInt32BE(20)}`
}

describe('PWA manifest', () => {
  it('has the required installability fields', () => {
    expect(manifest).toMatchObject({
      name: 'Asaltamontes Female',
      short_name: 'Asaltamontes',
      lang: 'es',
      id: '/',
      start_url: '/',
      scope: '/',
      display: 'standalone',
    })
    expect(manifest.theme_color).toMatch(/^#[0-9a-f]{6}$/i)
    expect(manifest.background_color).toMatch(/^#[0-9a-f]{6}$/i)
  })

  it('declares 192 and 512 any icons plus a 512 maskable one, all present in public/', () => {
    const icons = manifest.icons
    const has = (size, purpose) => icons.some((i) => i.sizes === size && i.purpose === purpose)
    expect(has('192x192', 'any')).toBe(true)
    expect(has('512x512', 'any')).toBe(true)
    expect(has('512x512', 'maskable')).toBe(true)
    for (const icon of icons) {
      const file = path.join(root, 'public', icon.src.replace(/^\//, ''))
      expect(fs.existsSync(file), icon.src).toBe(true)
      expect(pngSize(file)).toBe(icon.sizes)
    }
  })

  it('has a 180x180 apple-touch-icon and a favicon in public/', () => {
    expect(pngSize(path.join(root, 'public/apple-touch-icon.png'))).toBe('180x180')
    expect(fs.existsSync(path.join(root, 'public/favicon.png'))).toBe(true)
  })
})

describe('index.html', () => {
  it('links the manifest and icons with root-relative paths', () => {
    expect(html).toContain('<html lang="es">')
    expect(html).toContain('rel="manifest" href="/manifest.webmanifest"')
    expect(html).toContain('rel="apple-touch-icon" href="/apple-touch-icon.png"')
    expect(html).toContain('href="/favicon.png"')
    expect(html).not.toContain('/public/')
  })

  it('has light and dark theme-color and safe-area viewport', () => {
    expect(html).toMatch(/name="theme-color" content="#[0-9a-f]{6}" media="\(prefers-color-scheme: light\)"/i)
    expect(html).toMatch(/name="theme-color" content="#[0-9a-f]{6}" media="\(prefers-color-scheme: dark\)"/i)
    expect(html).toContain('viewport-fit=cover')
    expect(html).toContain('name="apple-mobile-web-app-capable"')
    expect(html).toContain('name="mobile-web-app-capable"')
  })

  // T29at: header and bottom bar sit on --background, so the status bar must match it
  it('theme-color matches --background in light and dark', () => {
    const css = fs.readFileSync(path.join(root, 'src/styles/global.css'), 'utf8')
    const light = css.match(/:root\s*{[^}]*--background:\s*(#[0-9a-f]+)/i)[1]
    const dark = css.match(/prefers-color-scheme: dark\)[^{]*{\s*:root[^{]*{[^}]*--background:\s*(#[0-9a-f]+)/i)[1]
    const hex = (c) => (c.length === 4 ? '#' + [...c.slice(1)].map((d) => d + d).join('') : c).toLowerCase()
    expect(html).toContain(`content="${hex(light)}" media="(prefers-color-scheme: light)"`)
    expect(html).toContain(`content="${hex(dark)}" media="(prefers-color-scheme: dark)"`)
  })
})
