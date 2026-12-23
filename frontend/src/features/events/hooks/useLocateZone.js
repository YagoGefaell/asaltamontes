import { useState } from 'react'
import { zoneAt } from '../services/places.service.js'
import { setHomeZoneRequest } from '../../users/services/users.service.js'
import { useAuth } from '../../auth/hooks/useAuth.js'
import i18n from '../../../i18n/index.js'

export const canLocate = () => typeof window !== 'undefined' && window.isSecureContext && 'geolocation' in navigator

// 1: permission denied; read when shown, so it follows the active language (T131)
const locateError = (code) => i18n.t(code === 1 ? 'events.locateZone.denied' : 'events.locateZone.error')

function currentPosition() {
  return new Promise((resolve, reject) => {
    // The city is all we need: a coarse, recent position is enough and answers sooner
    navigator.geolocation.getCurrentPosition(({ coords }) => resolve(coords), reject,
      { enableHighAccuracy: false, timeout: 10000, maximumAge: 600000 })
  })
}

/**
 * «Usar mi ubicación» (T59b, moved here for «Primeros pasos», T86a): the GPS is asked only when she taps it and only
 * the city and its centre are saved (D-052.12, D-055). `onSaved` runs after the zone is saved.
 */
export function useLocateZone(onSaved) {
  const { setCurrentUser } = useAuth() ?? {}
  const [locating, setLocating] = useState(false)
  const [error, setError] = useState(null)

  const locate = async () => {
    setLocating(true)
    setError(null)
    try {
      const coords = await currentPosition()
      const zone = await zoneAt({ latitude: coords.latitude, longitude: coords.longitude })
      if (!zone) throw new Error(locateError())
      const me = await setHomeZoneRequest(zone)
      setCurrentUser?.((previous) => (previous ? { ...previous, city: me?.city ?? zone.city, homeZone: me?.homeZone ?? zone } : previous))
      onSaved?.()
    } catch (err) {
      setError(locateError(err?.code))
    } finally {
      setLocating(false)
    }
  }

  return { locate, locating, error }
}
