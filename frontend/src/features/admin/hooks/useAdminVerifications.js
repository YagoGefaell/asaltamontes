import { useCallback, useEffect, useRef, useState } from 'react'
import { getVerificationRequestsRequest } from '../services/verification.service.js'

const LOAD_ERROR = 'No se han podido cargar las solicitudes.'

/** Pending requests for the seal, oldest first, with "load more". `remove` drops a resolved row without reloading. */
export function useAdminVerifications() {
  const [items, setItems] = useState([])
  const [hasMore, setHasMore] = useState(false)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const cursor = useRef(null)
  const generation = useRef(0)

  const load = useCallback(async (append) => {
    const mine = ++generation.current
    setLoading(true)
    setError('')
    try {
      const page = await getVerificationRequestsRequest({ before: append ? cursor.current : undefined })
      if (mine !== generation.current) return
      cursor.current = page.nextBefore
      setHasMore(page.hasMore)
      setItems((current) => {
        if (!append) return page.items
        const known = new Set(current.map((item) => item.id))
        return [...current, ...page.items.filter((item) => !known.has(item.id))]
      })
    } catch {
      if (mine === generation.current) setError(LOAD_ERROR)
    } finally {
      if (mine === generation.current) setLoading(false)
    }
  }, [])

  useEffect(() => {
    load(false)
  }, [load])

  const remove = useCallback((id) => setItems((current) => current.filter((item) => item.id !== id)), [])

  return { items, hasMore, loading, error, loadMore: () => load(true), reload: () => load(false), remove }
}
