import { useCallback, useEffect, useState } from 'react'
import { getAdminZonesRequest } from '../services/zones.service.js'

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
