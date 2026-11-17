import { describe, expect, it, vi } from 'vitest'
import { INVALIDATIONS, invalidate } from './invalidations'
import { queryKeys } from './queryKeys'

describe('invalidation map (T36)', () => {
  it('following touches her own counters and the profile of the other one, whatever the case of the username', () => {
    expect(INVALIDATIONS.follow('Ana')).toEqual([['me'], ['users', 'ana']])
    expect(queryKeys.user('ANA')).toEqual(queryKeys.user('ana'))
  })

  it('editing her profile touches her profile', () => {
    expect(INVALIDATIONS.updateProfile()).toEqual([['me']])
  })

  it('reactivating a user refreshes her detail, the user list and the figures (T46c)', () => {
    expect(INVALIDATIONS.adminUnsuspend('Ana')).toEqual([
      ['admin', 'users', 'detail', 'ana'],
      ['admin', 'users', 'list'],
      ['admin', 'stats'],
    ])
  })

  it('invalidates every key of the action, and is a no-op without a client', async () => {
    const queryClient = { invalidateQueries: vi.fn().mockResolvedValue(undefined) }
    await invalidate(queryClient, 'follow', 'bea')
    expect(queryClient.invalidateQueries.mock.calls.map(([arg]) => arg.queryKey)).toEqual([['me'], ['users', 'bea']])
    await expect(invalidate(null, 'follow', 'bea')).resolves.toBeUndefined()
  })
})
