import { beforeEach, describe, expect, it, vi } from 'vitest'
import { apiClient } from '../../../lib/api-client.js'
import { getVerificationRequestsRequest } from './verification.service.js'

vi.mock('../../../lib/api-client.js', () => ({ apiClient: { get: vi.fn(), post: vi.fn() } }))

describe('verification service', () => {
  beforeEach(() => vi.clearAllMocks())

  // Real shape of CursorPageDto: { items, nextBefore }, no hasMore (BUG-169).
  it('sends the cursor and derives hasMore from nextBefore', async () => {
    apiClient.get.mockResolvedValue({ items: [{ id: 'v1' }], nextBefore: 'c' })
    const page = await getVerificationRequestsRequest({ before: 'x' })
    expect(apiClient.get).toHaveBeenCalledWith('/api/admin/verification-requests?limit=20&before=x')
    expect(page).toEqual({ items: [{ id: 'v1' }], hasMore: true, nextBefore: 'c' })
  })

  it('has no more requests when the server gives no cursor', async () => {
    apiClient.get.mockResolvedValue({ items: [{ id: 'v1' }], nextBefore: null })
    await expect(getVerificationRequestsRequest()).resolves.toEqual({ items: [{ id: 'v1' }], hasMore: false, nextBefore: null })
  })

  it('tolerates an empty answer', async () => {
    apiClient.get.mockResolvedValue(undefined)
    await expect(getVerificationRequestsRequest()).resolves.toEqual({ items: [], hasMore: false, nextBefore: null })
  })
})
