import { useCallback, useEffect, useRef, useState } from 'react'
import { getAdminFeedbackRequest } from '../services/feedback.service.js'

const LOAD_ERROR = 'No se han podido cargar los comentarios.'

/** Feedback of a given status, newest first, with "load more". `patch` updates one item in place. */
export function useAdminFeedback(status) {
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
      const page = await getAdminFeedbackRequest({ status, before: append ? cursor.current : undefined })
      if (mine !== generation.current) return
      cursor.current = page.nextBefore
      setHasMore(page.hasMore)
      setItems((current) => (append ? [...current, ...page.items] : page.items))
    } catch {
      if (mine === generation.current) setError(LOAD_ERROR)
    } finally {
      if (mine === generation.current) setLoading(false)
    }
  }, [status])

  useEffect(() => {
    load(false)
  }, [load])

  const patch = useCallback((id, changes) => {
    setItems((current) => current.map((item) => (item.id === id ? { ...item, ...changes } : item)))
  }, [])

  return { items, hasMore, loading, error, loadMore: () => load(true), retry: () => load(false), patch }
}
