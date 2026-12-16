import { act, renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/users.service.js', () => ({ getFirstStepsRequest: vi.fn(), dismissFirstStepsRequest: vi.fn() }))

import { dismissFirstStepsRequest, getFirstStepsRequest } from '../services/users.service.js'
import { useFirstSteps } from './useFirstSteps.js'

beforeEach(() => vi.clearAllMocks())

describe('useFirstSteps (T86a)', () => {
  it('hidden until the server answers, then as it says', async () => {
    getFirstStepsRequest.mockResolvedValue({ visible: true, zone: true, community: false, event: false })
    const { result } = renderHook(() => useFirstSteps())
    expect(result.current.visible).toBe(false)
    await waitFor(() => expect(result.current.visible).toBe(true))
    expect(result.current.zone).toBe(true)
  })

  it('a failed request means no card', async () => {
    getFirstStepsRequest.mockRejectedValue(new Error('boom'))
    const { result } = renderHook(() => useFirstSteps())
    await waitFor(() => expect(getFirstStepsRequest).toHaveBeenCalled())
    expect(result.current.visible).toBe(false)
  })

  it('the zone saved from the card completes the last step and the card goes', async () => {
    getFirstStepsRequest.mockResolvedValue({ visible: true, photo: true, bio: true, zone: false, community: true, event: true })
    const { result } = renderHook(() => useFirstSteps())
    await waitFor(() => expect(result.current.visible).toBe(true))
    act(() => result.current.markZone())
    expect(result.current.visible).toBe(false)
  })

  it('closing it is remembered on the server; a failure does not bring it back now', async () => {
    getFirstStepsRequest.mockResolvedValue({ visible: true, zone: false, community: false, event: false })
    dismissFirstStepsRequest.mockRejectedValue(new Error('offline'))
    const { result } = renderHook(() => useFirstSteps())
    await waitFor(() => expect(result.current.visible).toBe(true))
    act(() => result.current.dismiss())
    expect(result.current.visible).toBe(false)
    expect(dismissFirstStepsRequest).toHaveBeenCalledTimes(1)
  })
})
