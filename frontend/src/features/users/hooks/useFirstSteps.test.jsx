import { act, renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../services/users.service.js', () => ({ getFirstStepsRequest: vi.fn(), dismissFirstStepsRequest: vi.fn() }))

import { dismissFirstStepsRequest, getFirstStepsRequest } from '../services/users.service.js'
import { seenKey, useFirstSteps } from './useFirstSteps.js'

beforeEach(() => {
  vi.clearAllMocks()
  window.localStorage.clear()
  dismissFirstStepsRequest.mockResolvedValue()
})

const all = { visible: true, photo: true, bio: true, zone: true, community: true, event: true }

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

  it('T101: a done step is shown once; the next time it is gone', async () => {
    getFirstStepsRequest.mockResolvedValue({ visible: true, photo: true, bio: false, zone: true, community: false, event: false })
    const first = renderHook(() => useFirstSteps('ana'))
    await waitFor(() => expect(first.result.current.visible).toBe(true))
    expect(first.result.current.gone).toEqual([])
    first.unmount()

    const again = renderHook(() => useFirstSteps('ana'))
    await waitFor(() => expect(again.result.current.visible).toBe(true))
    expect(again.result.current.gone).toEqual(['photo', 'zone'])
  })

  it('T101: a step undone and done again is shown once more', async () => {
    window.localStorage.setItem(seenKey('ana'), JSON.stringify(['event']))
    getFirstStepsRequest.mockResolvedValueOnce({ visible: true, event: false })
    const left = renderHook(() => useFirstSteps('ana'))
    await waitFor(() => expect(left.result.current.visible).toBe(true))
    left.unmount()

    getFirstStepsRequest.mockResolvedValueOnce({ visible: true, event: true })
    const back = renderHook(() => useFirstSteps('ana'))
    await waitFor(() => expect(back.result.current.visible).toBe(true))
    expect(back.result.current.gone).toEqual([])
  })

  it('T101: the zone saved from the card is shown ticked now and gone next time', async () => {
    getFirstStepsRequest.mockResolvedValueOnce({ visible: true, zone: false })
    const first = renderHook(() => useFirstSteps('ana'))
    await waitFor(() => expect(first.result.current.visible).toBe(true))
    act(() => first.result.current.markZone())
    expect(first.result.current.zone).toBe(true)
    expect(first.result.current.visible).toBe(true)
    first.unmount()

    getFirstStepsRequest.mockResolvedValueOnce({ visible: true, zone: true })
    const again = renderHook(() => useFirstSteps('ana'))
    await waitFor(() => expect(again.result.current.visible).toBe(true))
    expect(again.result.current.gone).toEqual(['zone'])
  })

  it('T101: all done is shown once; the next time the card closes for good', async () => {
    getFirstStepsRequest.mockResolvedValue(all)
    const first = renderHook(() => useFirstSteps('ana'))
    await waitFor(() => expect(first.result.current.visible).toBe(true))
    expect(dismissFirstStepsRequest).not.toHaveBeenCalled()
    first.unmount()

    const again = renderHook(() => useFirstSteps('ana'))
    await waitFor(() => expect(dismissFirstStepsRequest).toHaveBeenCalledTimes(1))
    expect(again.result.current.visible).toBe(false)
  })

  it('T101: what one user saw does not hide the steps of another', async () => {
    window.localStorage.setItem(seenKey('bea'), JSON.stringify(['photo']))
    getFirstStepsRequest.mockResolvedValue({ visible: true, photo: true })
    const { result } = renderHook(() => useFirstSteps('ana'))
    await waitFor(() => expect(result.current.visible).toBe(true))
    expect(result.current.gone).toEqual([])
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
