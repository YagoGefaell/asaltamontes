import { describe, expect, it, vi } from 'vitest'

vi.mock('../../../lib/api-client.js', () => ({ apiClient: { get: vi.fn() } }))

import { mergeFeedPage } from './posts.service.js'

const post = (id, createdAt) => ({ id, createdAt })
const card = (id, at, kind = 'PUBLISHED') => ({ event: { id }, at, kind })

describe('mergeFeedPage (T59c)', () => {
  it('puts each event card before the first post older than it', () => {
    const page = mergeFeedPage({
      items: [post('p1', '2026-12-15T10:00:00Z'), post('p2', '2026-12-15T08:00:00Z')],
      events: [card('e1', '2026-12-15T11:00:00Z'), card('e2', '2026-12-15T09:00:00Z'), card('e2', '2026-12-15T08:00:00Z', 'TOMORROW')],
      nextBefore: 'c1',
    })
    expect(page.items.map((item) => item.id)).toEqual(['event:e1:PUBLISHED', 'p1', 'event:e2:PUBLISHED', 'event:e2:TOMORROW', 'p2'])
    expect(page.items[0].feedEvent.event.id).toBe('e1')
    expect(page.nextBefore).toBe('c1')
  })

  it('keeps the cards older than every post at the end (last page), and works without posts or without cards', () => {
    expect(mergeFeedPage({ items: [post('p1', '2026-12-15T10:00:00Z')], events: [card('e1', '2026-12-01T00:00:00Z')] })
      .items.map((item) => item.id)).toEqual(['p1', 'event:e1:PUBLISHED'])
    expect(mergeFeedPage({ items: [], events: [card('e1', '2026-12-01T00:00:00Z')] }).items).toHaveLength(1)
    expect(mergeFeedPage({ items: [post('p1', '2026-12-15T10:00:00Z')], nextBefore: null }))
      .toEqual({ items: [post('p1', '2026-12-15T10:00:00Z')], nextBefore: null })
  })
})
