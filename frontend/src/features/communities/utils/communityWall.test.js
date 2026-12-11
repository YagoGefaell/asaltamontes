import { describe, expect, it, vi } from 'vitest'
import { createWallFetcher } from './communityWall'

const post = (id, day) => ({ id, createdAt: `2026-11-${String(day).padStart(2, '0')}T10:00:00Z` })
const event = (id, day) => ({ id, startsAt: `2026-11-${String(day).padStart(2, '0')}T08:00:00Z` })
const ids = (page) => page.items.map((item) => item.id)

/** Serves `all` newest first in pages of `size`, as the API: posts by cursor, events by page number. */
function postsApi(all, size) {
  return vi.fn(async (before) => {
    const start = before ? Number(before) : 0
    const end = start + size
    return { items: all.slice(start, end), nextBefore: end < all.length ? String(end) : null }
  })
}
function eventsApi(all, size) {
  return vi.fn(async (page) => ({ items: all.slice(page * size, page * size + size), hasMore: (page + 1) * size < all.length }))
}

describe('createWallFetcher (T65b)', () => {
  it('merges posts and past events newest first across pages, each item once', async () => {
    const posts = postsApi([post('p1', 20), post('p2', 15), post('p3', 9), post('p4', 2)], 2)
    const events = eventsApi([event('e1', 18), event('e2', 10), event('e3', 1)], 2)
    const fetchPage = createWallFetcher(posts, events)

    const seen = []
    let page = await fetchPage(null)
    seen.push(...ids(page))
    while (page.nextBefore) {
      page = await fetchPage(page.nextBefore)
      seen.push(...ids(page))
    }
    expect(seen).toEqual(['post:p1', 'event:e1', 'post:p2', 'event:e2', 'post:p3', 'post:p4', 'event:e3'])
  })

  it('stops a page where a source runs out of loaded items but has more to come', async () => {
    const posts = postsApi([post('p1', 20), post('p2', 19), post('p3', 3)], 2)
    const events = eventsApi([event('e1', 10)], 5)
    const first = await createWallFetcher(posts, events)(null)
    // p3 (not loaded yet) could be newer than e1: it waits
    expect(ids(first)).toEqual(['post:p1', 'post:p2'])
    expect(first.nextBefore).not.toBeNull()
  })

  it('an empty wall ends at once', async () => {
    const page = await createWallFetcher(postsApi([], 10), eventsApi([], 10))(null)
    expect(page.items).toEqual([])
    expect(page.nextBefore).toBeNull()
  })

  it('posts she cannot see (404) leave only the events; any other error is the list error', async () => {
    const notFound = Object.assign(new Error('Comunidad no encontrada'), { status: 404 })
    const page = await createWallFetcher(vi.fn().mockRejectedValue(notFound), eventsApi([event('e1', 1)], 10))(null)
    expect(ids(page)).toEqual(['event:e1'])
    expect(page.nextBefore).toBeNull()

    const failing = createWallFetcher(vi.fn().mockRejectedValue(new Error('Sin conexión')), eventsApi([], 10))
    await expect(failing(null)).rejects.toThrow('Sin conexión')
  })
})
