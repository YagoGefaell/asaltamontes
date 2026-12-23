import { act, renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/communities.service', () => ({ getCommunityRequest: vi.fn() }))

import { getCommunityRequest } from '../services/communities.service'
import { useCommunityDetail } from './useCommunityDetail.js'

beforeEach(() => getCommunityRequest.mockReset())

describe('useCommunityDetail (T127)', () => {
  it('marks a request without an answer as offline, and refetch clears it', async () => {
    getCommunityRequest.mockRejectedValueOnce(new TypeError('Failed to fetch')).mockResolvedValueOnce({ id: 'c1', slug: 'cabras' })
    const { result } = renderHook(() => useCommunityDetail('cabras'))
    await waitFor(() => expect(result.current.offline).toBe(true))
    act(() => result.current.refetch())
    await waitFor(() => expect(result.current.community).toEqual({ id: 'c1', slug: 'cabras' }))
    expect(result.current.offline).toBe(false)
  })

  it('a 404 is not offline', async () => {
    getCommunityRequest.mockRejectedValueOnce(Object.assign(new Error('No existe'), { status: 404 }))
    const { result } = renderHook(() => useCommunityDetail('nada'))
    await waitFor(() => expect(result.current.error).toBe('No existe'))
    expect(result.current.offline).toBe(false)
  })
})
