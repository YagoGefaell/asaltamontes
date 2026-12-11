import { apiClient } from '../../../lib/api-client.js'

// Zones of the communities (T82, D-064.2): every community picks one of this list.

/** The zones a community may pick, by name: [{ slug, name, country }]. */
export async function getZonesRequest() {
  const zones = await apiClient.get('/api/zones')
  return Array.isArray(zones) ? zones : []
}

/** D-064.3: the communities already in the zone, the verified ones first (a few at most). */
export async function getZoneCommunitiesRequest(slug) {
  const communities = await apiClient.get(`/api/zones/${encodeURIComponent(slug)}/communities`)
  return Array.isArray(communities) ? communities : []
}

/** «Mi zona no está»: the request lands in the panel. */
export const requestZoneRequest = (name) => apiClient.post('/api/zones/requests', { name: name.trim() })
