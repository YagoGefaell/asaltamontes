import { beforeEach, describe, expect, it, vi } from 'vitest'

const get = vi.fn()
vi.mock('../../../lib/api-client.js', () => ({ apiClient: { get: (...args) => get(...args) } }))

const { getRecommendedUsersRequest, getUsersByUsername } = await import('./users.service.js')

describe('recommended users request (T32)', () => {
  beforeEach(() => get.mockReset())

  it('asks for one page with limit and opaque cursor and returns items and nextBefore', async () => {
    get.mockResolvedValue({ items: [{ username: 'cris' }], nextBefore: 'abc' })
    await expect(getRecommendedUsersRequest({ cursor: 'xyz', limit: 10 })).resolves.toEqual({ items: [{ username: 'cris' }], nextBefore: 'abc' })
    expect(get).toHaveBeenCalledWith('/api/recommendations/users?limit=10&cursor=xyz')
  })

  it('omits the cursor on the first page and tolerates an empty answer', async () => {
    get.mockResolvedValue({})
    await expect(getRecommendedUsersRequest()).resolves.toEqual({ items: [], nextBefore: null })
    expect(get).toHaveBeenCalledWith('/api/recommendations/users?limit=10')
  })
})

describe('user search by text (BUG-058)', () => {
  beforeEach(() => get.mockReset())

  it('encodes the typed text so it cannot inject or cut query parameters', async () => {
    get.mockResolvedValue({ content: [{ username: 'ana' }] })
    await expect(getUsersByUsername('  ma&size=1#x 100% +  ')).resolves.toEqual([{ username: 'ana' }])
    expect(get).toHaveBeenCalledWith('/api/users/search?query=ma%26size%3D1%23x%20100%25%20%2B')
  })
})
