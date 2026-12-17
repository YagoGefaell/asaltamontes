import { useEffect, useState } from 'react'
import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { STALE } from '../../../lib/query/queryClient.js'
import { queryKeys } from '../../../lib/query/queryKeys.js'
import { getAdminMetricsRequest, getAdminStatsRequest, getAdminUserRequest, getAdminUsersRequest } from '../services/admin.service.js'

/** «Conectadas ahora» is read from memory by the server: asking every 30 s is free, and only while the tab is visible. */
export const STATS_REFRESH_MS = 30 * 1000

/** Service figures (T46c). Reused for 1 min; refreshed every 30 s while the page is visible. */
export function useAdminStats() {
  return useQuery({
    queryKey: queryKeys.adminStats(),
    queryFn: getAdminStatsRequest,
    staleTime: STALE.adminStats,
    refetchInterval: STATS_REFRESH_MS,
    refetchIntervalInBackground: false,
    retry: (count, error) => error?.status !== 403 && count < 1,
  })
}

/** Product metrics (T69c). The server caches them 5 min, so they are reused as long. */
export function useAdminMetrics() {
  return useQuery({
    queryKey: queryKeys.adminMetrics(),
    queryFn: getAdminMetricsRequest,
    staleTime: STALE.adminMetrics,
    retry: (count, error) => error?.status !== 403 && count < 1,
  })
}

/** A value that follows `value` after `delay` ms without changing (to not ask the server on every key). */
export function useDebounced(value, delay = 300) {
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const timer = setTimeout(() => setDebounced(value), delay)
    return () => clearTimeout(timer)
  }, [value, delay])
  return debounced
}

/** The user list for a search and status, paged by opaque cursor. Always refreshed on entering (staleTime 0). */
export function useAdminUsers({ q, status }) {
  return useInfiniteQuery({
    queryKey: queryKeys.adminUsers({ q, status }),
    queryFn: ({ pageParam }) => getAdminUsersRequest({ q, status, cursor: pageParam }),
    initialPageParam: null,
    getNextPageParam: (last) => last.nextBefore ?? undefined,
    retry: (count, error) => error?.status !== 403 && count < 1,
  })
}

/**
 * One user's detail. No reuse (gcTime 0 and staleTime 0): every successful read is written to the audit log, and the
 * email must not stay in the data cache after leaving the screen.
 */
export function useAdminUser(username) {
  return useQuery({
    queryKey: queryKeys.adminUser(username),
    queryFn: () => getAdminUserRequest(username),
    gcTime: 0,
    refetchOnWindowFocus: false, // each read is audited: not one per focus or reconnection
    refetchOnReconnect: false,
    retry: (count, error) => error?.status !== 404 && error?.status !== 403 && count < 1,
  })
}
