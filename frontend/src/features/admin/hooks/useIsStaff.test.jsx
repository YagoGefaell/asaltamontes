import { renderHook } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useIsStaff } from './useIsStaff.js'
import { useIsAdmin } from './useIsAdmin.js'
import * as admin from '../services/admin.service.js'

const auth = vi.hoisted(() => ({ currentUser: null }))
vi.mock('../../auth/hooks/useAuth.js', () => ({ useAuth: () => ({ currentUser: auth.currentUser }) }))
vi.mock('../services/admin.service.js', () => ({
  getAdminReportsRequest: vi.fn(),
  getAdminInvitesRequest: vi.fn(),
}))

const as = (role) => {
  auth.currentUser = { username: 'ana', role }
}

describe('useIsStaff (T119)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    auth.currentUser = null
  })

  it('waits while her account is not loaded', () => {
    expect(renderHook(() => useIsStaff()).result.current).toBe('checking')
  })

  it('is staff for MODERATOR and ADMIN, denied for anyone else', () => {
    as('MODERATOR')
    expect(renderHook(() => useIsStaff()).result.current).toBe('staff')
    as('ADMIN')
    expect(renderHook(() => useIsStaff()).result.current).toBe('staff')
    as('USER')
    expect(renderHook(() => useIsStaff()).result.current).toBe('denied')
    auth.currentUser = { username: 'ana' }
    expect(renderHook(() => useIsStaff()).result.current).toBe('denied')
  })

  it('never probes the moderation API', () => {
    as('USER')
    renderHook(() => useIsStaff())
    renderHook(() => useIsAdmin())
    expect(admin.getAdminReportsRequest).not.toHaveBeenCalled()
    expect(admin.getAdminInvitesRequest).not.toHaveBeenCalled()
  })
})

describe('useIsAdmin (T119)', () => {
  beforeEach(() => {
    auth.currentUser = null
  })

  it('is admin only for ADMIN', () => {
    expect(renderHook(() => useIsAdmin()).result.current).toBe('checking')
    as('ADMIN')
    expect(renderHook(() => useIsAdmin()).result.current).toBe('admin')
    as('MODERATOR')
    expect(renderHook(() => useIsAdmin()).result.current).toBe('denied')
  })

  it('is denied when not enabled', () => {
    as('ADMIN')
    expect(renderHook(() => useIsAdmin(false)).result.current).toBe('denied')
  })
})
