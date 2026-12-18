import { afterEach, describe, expect, it, vi } from 'vitest'
import { drawMemoryCard, memoryCardText, saveMemoryCard } from './memoryCard.js'

const memory = {
  type: 'MEETUP',
  startsAt: '2026-12-12T08:30:00Z',
  timezone: 'Europe/Madrid',
  place: 'Fuente de la Teja',
  distanceKm: 14.5,
  communityName: 'Trail Madrid',
  attendeeCount: 12,
  next: { id: '0193b3c1-7f00-7000-8000-000000000001', startsAt: '2026-12-19T08:30:00Z', timezone: 'Europe/Madrid' },
}

/** A 2D context that records what is written, with a fixed width per character. */
function fakeContext() {
  const texts = []
  const gradient = { addColorStop: vi.fn() }
  return {
    texts,
    font: '',
    fillStyle: '',
    createLinearGradient: () => gradient,
    fillRect: vi.fn(),
    drawImage: vi.fn(),
    measureText: (text) => ({ width: text.length * 20 }),
    fillText: (text) => texts.push(text),
  }
}

describe('memoryCardText (T89b)', () => {
  it('carries the date, the place, the community, the count and the public link of the next one', () => {
    const text = memoryCardText(memory, 'https://asaltamontes.example')
    expect(text.kicker).toBe('Salida abierta · 14,5 km')
    expect(text.day).toBe('12')
    expect(text.month).toBe('diciembre 2026')
    expect(text.weekday).toBe('sábado')
    expect(text.place).toBe('Fuente de la Teja')
    expect(text.community).toBe('Trail Madrid')
    expect(text.people).toBe('12 apuntadas')
    expect(text.next).toEqual({
      label: 'Próxima: sábado, 19 de diciembre',
      url: 'https://asaltamontes.example/q/0193b3c1-7f00-7000-8000-000000000001',
    })
  })

  it('leaves out what the server did not send (private community, no next one, nobody)', () => {
    const text = memoryCardText({ ...memory, communityName: null, next: null, attendeeCount: 1, distanceKm: null }, 'https://x')
    expect(text.community).toBeNull()
    expect(text.next).toBeNull()
    expect(text.people).toBe('1 apuntada')
    expect(text.kicker).toBe('Salida abierta')
  })

  it('calls a training without a community just «Entreno» (T112)', () => {
    expect(memoryCardText({ ...memory, type: 'TRAINING', communityName: null, distanceKm: null }, 'https://x').kicker).toBe('Entreno')
  })
})

describe('drawMemoryCard (T89b)', () => {
  it('writes only the memory data: no title, no names', () => {
    const ctx = fakeContext()
    // A memory never has these fields; if it had them, they would not be drawn
    drawMemoryCard(ctx, memoryCardText({ ...memory, title: 'Con Lucía', organizerFullName: 'Lucía' }, 'https://x'), null)
    const all = ctx.texts.join(' | ')
    expect(all).toContain('Fuente de la Teja')
    expect(all).toContain('Trail Madrid · 12 apuntadas')
    expect(all).toContain('x/q/0193b3c1-7f00-7000-8000-000000000001')
    expect(all).not.toContain('https://')
    expect(all).toContain('SALIDA ABIERTA · 14,5 KM')
    expect(all).not.toMatch(/Lucía/)
    expect(ctx.drawImage).not.toHaveBeenCalled()
  })

  it('draws the chosen photo behind, covering the card', () => {
    const ctx = fakeContext()
    drawMemoryCard(ctx, memoryCardText(memory, 'https://x'), { width: 1000, height: 1000 })
    expect(ctx.drawImage).toHaveBeenCalledWith(expect.anything(), -420, 0, 1920, 1920)
  })

  it('puts the community and the count on two lines when they do not fit in one', () => {
    const ctx = fakeContext()
    drawMemoryCard(ctx, memoryCardText({ ...memory, communityName: 'Comunidad de corredoras de montaña' }, 'https://x'), null)
    expect(ctx.texts).toContain('Comunidad de corredoras de montaña')
    expect(ctx.texts).toContain('12 apuntadas')
  })

  it('cuts a long place to two lines', () => {
    const ctx = fakeContext()
    drawMemoryCard(ctx, memoryCardText({ ...memory, place: 'palabra '.repeat(40) }, 'https://x'), null)
    expect(ctx.texts.filter((t) => t.startsWith('palabra'))).toHaveLength(2)
    expect(ctx.texts.some((t) => t.endsWith('…'))).toBe(true)
  })
})

describe('saveMemoryCard (T89b)', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    delete navigator.share
    delete navigator.canShare
  })

  it('opens the share sheet with only the image on phones, where it can be saved to the photos', async () => {
    navigator.share = vi.fn().mockResolvedValue()
    navigator.canShare = vi.fn().mockReturnValue(true)
    const result = await saveMemoryCard(new Blob(['x'], { type: 'image/jpeg' }))
    expect(result).toBe('shared')
    const shared = navigator.share.mock.calls[0][0]
    expect(shared.files[0].name).toBe('recuerdo-asaltamontes.jpg')
    expect(Object.keys(shared)).toEqual(['files'])
  })

  it('closing the share sheet is not an error', async () => {
    navigator.share = vi.fn().mockRejectedValue(Object.assign(new Error('x'), { name: 'AbortError' }))
    navigator.canShare = vi.fn().mockReturnValue(true)
    await expect(saveMemoryCard(new Blob(['x']))).resolves.toBe('cancelled')
  })

  it('downloads it elsewhere', async () => {
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
    URL.createObjectURL = vi.fn().mockReturnValue('blob:card')
    URL.revokeObjectURL = vi.fn()
    await expect(saveMemoryCard(new Blob(['x']))).resolves.toBe('downloaded')
    expect(click).toHaveBeenCalled()
    click.mockRestore()
  })
})
