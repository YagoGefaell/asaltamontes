import { useState, useEffect, useCallback } from 'react'
import { getCommunityRequest } from '../services/communities.service'
import { isConnectionError } from '../../../lib/api-client.js'
import i18n from '../../../i18n/index.js'

// BUG-203: the result remembers the slug it was asked for. While another slug loads, the previous
// community is not returned (so the page never shows it nor redirects to it) and late answers are dropped.
// `offline`: the error is a request without an answer (T127).
export function useCommunityDetail(slug) {
  const [result, setResult] = useState({ slug: null, community: null, error: null, offline: false })
  const [reloads, setReloads] = useState(0)

  useEffect(() => {
    if (!slug) return undefined

    let current = true
    getCommunityRequest(slug)
      .then((communityData) => {
        if (current) setResult({ slug, community: communityData, error: null, offline: false })
      })
      .catch((err) => {
        if (current) setResult({ slug, community: null, error: err.message || i18n.t('serviceErrors.communities.detail'), offline: isConnectionError(err) })
      })
    return () => {
      current = false
    }
  }, [slug, reloads])

  const refetch = useCallback(() => {
    setResult((prev) => ({ ...prev, slug: null }))
    setReloads((n) => n + 1)
  }, [])

  const setCommunity = useCallback((update) => {
    setResult((prev) => ({
      ...prev,
      community: typeof update === 'function' ? update(prev.community) : update,
    }))
  }, [])

  const fresh = Boolean(slug) && result.slug === slug
  const community = fresh ? result.community : null
  const error = !slug ? i18n.t('community.invalidSlug') : fresh ? result.error : null
  const loading = Boolean(slug) && !fresh
  const offline = fresh && result.offline

  return { community, setCommunity, loading, error, offline, refetch }
}
