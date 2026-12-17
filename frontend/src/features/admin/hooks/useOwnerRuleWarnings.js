import { useCallback, useEffect, useRef, useState } from 'react'
import { getOwnerRuleWarningsRequest } from '../services/coordinators.service.js'

const LOAD_ERROR = 'No se ha podido cargar la lista.'

/** T76 (D-061.3): verified communities breaking the owner rule, oldest seal first, with "load more". */
export function useOwnerRuleWarnings() {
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
      const page = await getOwnerRuleWarningsRequest({ before: append ? cursor.current : undefined })
      if (mine !== generation.current) return
      cursor.current = page.nextBefore
      setHasMore(Boolean(page.nextBefore))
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

  return { items, hasMore, loading, error, loadMore: () => load(true), reload: () => load(false) }
}
