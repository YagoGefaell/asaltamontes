import { useEffect, useState } from 'react'
import { getFollowRequestsRequest } from '../services/users.service'

/** T40b: total of pending requests to follow her private profile and the latest one (from the real list, not the notifications). */
export function useFollowRequestsSummary() {
  const [summary, setSummary] = useState({ total: 0, latest: null })

  useEffect(() => {
    let cancelled = false
    getFollowRequestsRequest(0, 1)
      .then((page) => { if (!cancelled) setSummary({ total: page.totalElements ?? 0, latest: page.content?.[0] ?? null }) })
      .catch(() => {})
    return () => { cancelled = true }
  }, [])

  return summary
}
