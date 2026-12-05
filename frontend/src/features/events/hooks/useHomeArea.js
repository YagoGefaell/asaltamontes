import { useEffect, useState } from 'react'
import { useAuth } from '../../auth/hooks/useAuth'
import { locateCity } from '../services/places.service.js'

/**
 * Centre of a city, located in the background (Photon). `undefined` while it is being located, null without a city,
 * when it is not found or on error, and { latitude, longitude } once known.
 */
export function useCityCenter(city) {
  const name = city?.trim() || ''
  const [found, setFound] = useState({ name: '', area: null })

  useEffect(() => {
    if (!name) return undefined
    const controller = new AbortController()
    locateCity(name, { signal: controller.signal })
      .then((area) => setFound({ name, area }))
      .catch((error) => {
        // without a reference the map and the suggestions are just less local
        if (error?.name !== 'AbortError') setFound({ name, area: null })
      })
    return () => controller.abort()
  }, [name])

  if (!name) return null
  return found.name === name ? found.area : undefined
}

/**
 * Her zone (T59a, D-055): the centre saved with it or, failing that, the city in her profile located in the background.
 * The form opens the map there and ranks place suggestions near it. Same values as {@link useCityCenter}.
 */
export function useHomeArea() {
  const { currentUser } = useAuth()
  const zone = currentUser?.homeZone
  const saved = zone?.latitude != null && zone?.longitude != null
  const located = useCityCenter(saved ? '' : currentUser?.city)
  return saved ? { latitude: zone.latitude, longitude: zone.longitude } : located
}
