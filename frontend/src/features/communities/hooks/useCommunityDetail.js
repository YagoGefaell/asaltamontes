import { useState, useEffect, useCallback } from 'react'
import { getCommunityRequest } from '../services/communities.service'

// BUG-203: the result remembers the slug it was asked for. While another slug loads, the previous
// community is not returned (so the page never shows it nor redirects to it) and late answers are dropped.
export function useCommunityDetail(slug) {
  const [result, setResult] = useState({ slug: null, community: null, error: null })
  const [reloads, setReloads] = useState(0)

  useEffect(() => {
    if (!slug) return undefined

    let current = true
    getCommunityRequest(slug)
      .then((communityData) => {
        if (current) setResult({ slug, community: communityData, error: null })
      })
      .catch((err) => {
        if (current) setResult({ slug, community: null, error: err.message || 'Error cargando comunidad' })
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
  const error = !slug ? 'Nombre de comunidad inválido' : fresh ? result.error : null
  const loading = Boolean(slug) && !fresh

  return { community, setCommunity, loading, error, refetch }
}
