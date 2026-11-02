import { useCallback, useEffect, useRef, useState } from 'react'
import { getAdminInvitesRequest } from '../services/admin.service.js'

const LOAD_ERROR = 'No se han podido cargar las invitaciones.'

/** Invitation codes, newest first, with "load more". `reload` starts again from the first page. */
export function useAdminInvites() {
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
      const page = await getAdminInvitesRequest({ before: append ? cursor.current : undefined })
      if (mine !== generation.current) return
      cursor.current = page.nextBefore
      setHasMore(page.hasMore)
      setItems((current) => (append ? [...current, ...page.items] : page.items))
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
