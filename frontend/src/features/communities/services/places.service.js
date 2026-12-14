import { apiClient } from '../../../lib/api-client.js'

// The place of a community (D-081): its town. The zone is not picked: the backend gives it from the town.

/**
 * The communities near a town ({ latitude, longitude }), offered while creating one there: those in its zone or close
 * to it, the verified ones first (a few at most).
 */
export async function getNearbyCommunitiesRequest({ latitude, longitude }) {
  const params = new URLSearchParams({ lat: String(latitude), lng: String(longitude) })
  const communities = await apiClient.get(`/api/places/communities?${params}`)
  return Array.isArray(communities) ? communities : []
}

/** The place as the API takes it, from what the picker holds. */
export const toPlaceBody = (place) => ({
  name: place.name,
  province: place.province || null,
  country: place.country,
  latitude: place.latitude,
  longitude: place.longitude,
})
