import { eventTypeLabel } from './eventFormat.js'

/**
 * T89b (P5, brief D-2): the «Recuerdo» card, a story-sized image (1080×1920) drawn in the browser. Its text comes only
 * from GET /memory, which carries no title and no names; the photo is the one she chose.
 */
export const CARD_WIDTH = 1080
export const CARD_HEIGHT = 1920

const LOCALE = 'es-ES'
const MARGIN = 88
const TEXT_WIDTH = CARD_WIDTH - 2 * MARGIN
const WHITE = 'white'
const SOFT = 'rgba(255, 255, 255, 0.82)'

function inZone(iso, timeZone, options) {
  const format = (zone) => new Intl.DateTimeFormat(LOCALE, { ...options, timeZone: zone }).format(new Date(iso))
  try {
    return format(timeZone || undefined)
  } catch {
    return format(undefined)
  }
}

/** The texts of the card, in drawing order. Pure, so the content is tested without a canvas. */
export function memoryCardText(memory, origin = window.location.origin) {
  const distance = memory.distanceKm != null
    ? `${Number(memory.distanceKm).toLocaleString(LOCALE, { maximumFractionDigits: 1 })} km`
    : null
  const count = Number(memory.attendeeCount) || 0
  const next = memory.next
  return {
    kicker: [memory.type && eventTypeLabel(memory.type, memory.communityName), distance].filter(Boolean).join(' · '),
    day: inZone(memory.startsAt, memory.timezone, { day: 'numeric' }),
    month: inZone(memory.startsAt, memory.timezone, { month: 'long', year: 'numeric' }).replace(/ de /, ' '),
    weekday: inZone(memory.startsAt, memory.timezone, { weekday: 'long' }),
    place: memory.place || null,
    community: memory.communityName || null,
    people: count > 0 ? (count === 1 ? '1 apuntada' : `${count} apuntadas`) : null,
    next: next
      ? {
          label: `Próxima: ${inZone(next.startsAt, next.timezone, { weekday: 'long', day: 'numeric', month: 'long' })}`,
          url: `${origin}/q/${next.id}`,
        }
      : null,
  }
}

const font = (weight, size, family) => `${weight} ${size}px ${family}`

/** The largest size (down to `min`) at which `text` fits in one line. */
function fitSize(ctx, text, weight, size, min, family) {
  let current = size
  ctx.font = font(weight, current, family)
  while (current > min && ctx.measureText(text).width > TEXT_WIDTH) {
    current -= 2
    ctx.font = font(weight, current, family)
  }
  return current
}

/** Words into at most `maxLines` lines of the text width; the last one ends in «…» if it does not fit. */
function wrap(ctx, text, maxLines) {
  const words = text.split(/\s+/).filter(Boolean)
  const lines = []
  let line = ''
  for (const word of words) {
    const candidate = line ? `${line} ${word}` : word
    if (ctx.measureText(candidate).width <= TEXT_WIDTH || !line) {
      line = candidate
    } else {
      lines.push(line)
      line = word
    }
  }
  if (line) lines.push(line)
  if (lines.length <= maxLines) return lines
  const kept = lines.slice(0, maxLines)
  let last = kept[maxLines - 1]
  while (last.length > 1 && ctx.measureText(`${last}…`).width > TEXT_WIDTH) last = last.slice(0, -1)
  kept[maxLines - 1] = `${last.trimEnd()}…`
  return kept
}

function drawCover(ctx, image) {
  const scale = Math.max(CARD_WIDTH / image.width, CARD_HEIGHT / image.height)
  const width = image.width * scale
  const height = image.height * scale
  ctx.drawImage(image, (CARD_WIDTH - width) / 2, (CARD_HEIGHT - height) / 2, width, height)
}

/**
 * Draws the card on a 1080×1920 context: the photo (or the brand colour) behind, the text at the bottom over a shade,
 * the next public event at the very bottom.
 */
export function drawMemoryCard(ctx, text, image, { family = 'system-ui, sans-serif', brand = 'teal', brandDark = 'black', accent = 'orange' } = {}) {
  if (image) {
    drawCover(ctx, image)
  } else {
    const background = ctx.createLinearGradient(0, 0, 0, CARD_HEIGHT)
    background.addColorStop(0, brand)
    background.addColorStop(1, brandDark)
    ctx.fillStyle = background
    ctx.fillRect(0, 0, CARD_WIDTH, CARD_HEIGHT)
  }
  // Shades so white text reads on any photo
  const top = ctx.createLinearGradient(0, 0, 0, 320)
  top.addColorStop(0, 'rgba(0, 0, 0, 0.45)')
  top.addColorStop(1, 'rgba(0, 0, 0, 0)')
  ctx.fillStyle = top
  ctx.fillRect(0, 0, CARD_WIDTH, 320)
  const bottom = ctx.createLinearGradient(0, CARD_HEIGHT * 0.38, 0, CARD_HEIGHT)
  bottom.addColorStop(0, 'rgba(0, 0, 0, 0)')
  bottom.addColorStop(0.45, 'rgba(0, 0, 0, 0.55)')
  bottom.addColorStop(1, 'rgba(0, 0, 0, 0.85)')
  ctx.fillStyle = bottom
  ctx.fillRect(0, CARD_HEIGHT * 0.38, CARD_WIDTH, CARD_HEIGHT * 0.62)

  ctx.textAlign = 'left'
  ctx.textBaseline = 'alphabetic'
  ctx.fillStyle = WHITE
  ctx.font = font(800, 40, family)
  ctx.fillText('ASALTAMONTES FEMALE', MARGIN, 150)

  // Laid out from the bottom up: each block moves `y` above itself
  let y = CARD_HEIGHT - 120
  if (text.next) {
    ctx.fillStyle = SOFT
    const shown = text.next.url.replace(/^https?:\/\//, '')
    const urlSize = fitSize(ctx, shown, 500, 30, 18, family)
    ctx.font = font(500, urlSize, family)
    ctx.fillText(shown, MARGIN, y)
    y -= urlSize + 22
    ctx.fillStyle = accent
    const labelSize = fitSize(ctx, text.next.label, 700, 44, 28, family)
    ctx.font = font(700, labelSize, family)
    ctx.fillText(text.next.label, MARGIN, y)
    y -= labelSize + 72
  }

  const details = [text.community, text.people].filter(Boolean)
  if (details.length > 0) {
    ctx.fillStyle = SOFT
    ctx.font = font(500, 44, family)
    // On one line if it fits; else the community and the count each on its own line
    const joined = details.join(' · ')
    const lines = ctx.measureText(joined).width <= TEXT_WIDTH ? [joined] : details.map((d) => wrap(ctx, d, 1)[0])
    for (const line of lines.reverse()) {
      ctx.fillText(line, MARGIN, y)
      y -= 58
    }
    y -= 6
  }
  if (text.place) {
    ctx.fillStyle = WHITE
    ctx.font = font(700, 60, family)
    for (const line of wrap(ctx, text.place, 2).reverse()) {
      ctx.fillText(line, MARGIN, y)
      y -= 76
    }
    y -= 36
  }

  ctx.fillStyle = WHITE
  ctx.font = font(500, 56, family)
  ctx.fillText(`${text.weekday} · ${text.month}`, MARGIN, y)
  y -= 76
  ctx.font = font(800, 240, family)
  ctx.fillText(text.day, MARGIN - 8, y)
  y -= 250

  if (text.kicker) {
    ctx.fillStyle = accent
    const kickerSize = fitSize(ctx, text.kicker.toUpperCase(), 800, 40, 24, family)
    ctx.font = font(800, kickerSize, family)
    ctx.fillText(text.kicker.toUpperCase(), MARGIN, y)
  }
}

/** Loads a (signed, same-origin) photo as something a canvas can draw without being tainted. */
export async function loadCardImage(url) {
  const response = await fetch(url, { credentials: 'same-origin' })
  if (!response.ok) throw new Error('No se ha podido cargar la foto')
  const blob = await response.blob()
  if (typeof createImageBitmap === 'function') return createImageBitmap(blob)
  const objectUrl = URL.createObjectURL(blob)
  try {
    return await new Promise((resolve, reject) => {
      const image = new Image()
      image.onload = () => resolve(image)
      image.onerror = () => reject(new Error('No se ha podido cargar la foto'))
      image.src = objectUrl
    })
  } finally {
    URL.revokeObjectURL(objectUrl)
  }
}

/** The card as a JPEG blob, with the font of the app. */
export async function renderMemoryCard(memory, image) {
  const canvas = document.createElement('canvas')
  canvas.width = CARD_WIDTH
  canvas.height = CARD_HEIGHT
  const ctx = canvas.getContext('2d')
  if (!ctx) throw new Error('Tu navegador no puede crear la imagen')
  // The font of the app, in every weight the card uses: a weight the page has not shown yet is not loaded
  const family = getComputedStyle(document.body).fontFamily || undefined
  if (family && document.fonts?.load) {
    await Promise.all([500, 700, 800].map((weight) => document.fonts.load(font(weight, 40, family)).catch(() => null)))
  }
  // Fixed colours from tokens.css (the same in light and dark)
  const root = getComputedStyle(document.documentElement)
  const token = (name) => root.getPropertyValue(name).trim() || undefined
  drawMemoryCard(ctx, memoryCardText(memory), image, {
    family,
    brand: token('--memory-card-brand'),
    brandDark: token('--memory-card-brand-dark'),
    accent: token('--memory-card-accent'),
  })
  return new Promise((resolve, reject) => {
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('No se ha podido crear la imagen'))), 'image/jpeg', 0.92)
  })
}

/**
 * «Guardar imagen»: on phones the share sheet with only the image, where «Guardar imagen» / «Guardar en Fotos» (and
 * Instagram) are; elsewhere the image is downloaded. Returns 'shared', 'downloaded' or 'cancelled' (she closed the sheet).
 */
export async function saveMemoryCard(blob) {
  const file = new File([blob], 'recuerdo-asaltamontes.jpg', { type: blob.type || 'image/jpeg' })
  if (canShareFiles(file)) {
    try {
      await navigator.share({ files: [file] })
      return 'shared'
    } catch (error) {
      if (error?.name === 'AbortError') return 'cancelled'
      throw new Error('No se ha podido guardar la imagen')
    }
  }
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = file.name
  document.body.appendChild(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(url), 10000)
  return 'downloaded'
}

export function canShareFiles(file) {
  if (typeof navigator === 'undefined' || typeof navigator.share !== 'function' || typeof navigator.canShare !== 'function') return false
  const probe = file || new File([''], 'recuerdo.jpg', { type: 'image/jpeg' })
  try {
    return navigator.canShare({ files: [probe] })
  } catch {
    return false
  }
}
