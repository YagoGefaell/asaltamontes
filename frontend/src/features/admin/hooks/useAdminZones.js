import { useCallback, useEffect, useRef, useState } from 'react'
import { getAdminZonesRequest, getZoneRequestsRequest } from '../services/zones.service.js'

/** Every zone for the panel (T82); `replace` puts a saved one in place, `reload` fetches them again. */
export function useAdminZones() {
  const [zones, setZones] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const reload = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      setZones(await getAdminZonesRequest())
    } catch {
      setError('No se han podido cargar las zonas.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    reload()
  }, [reload])

  const replace = useCallback((saved) => setZones((current) => {
    const rest = current.filter((zone) => zone.id !== saved.id)
    return [...rest, saved].sort((a, b) => a.name.localeCompare(b.name, 'es'))
  }), [])
  const remove = useCallback((id) => setZones((current) => current.filter((zone) => zone.id !== id)), [])

  return { zones, loading, error, reload, replace, remove }
}

/** Pending requests for a missing zone, oldest first, with "load more". `remove` drops a resolved row. */
export function useAdminZoneRequests() {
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
      const page = await getZoneRequestsRequest({ before: append ? cursor.current : undefined })
      if (mine !== generation.current) return
      cursor.current = page.nextBefore
      setHasMore(Boolean(page.nextBefore))
      setItems((current) => {
        if (!append) return page.items
        const known = new Set(current.map((item) => item.id))
        return [...current, ...page.items.filter((item) => !known.has(item.id))]
      })
    } catch {
      if (mine === generation.current) setError('No se han podido cargar las peticiones.')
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
