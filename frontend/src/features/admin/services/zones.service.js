import { apiClient } from '../../../lib/api-client.js'

// Panel: the list of zones and the requests for a missing one (T82). ADMIN only: the backend answers 403 to anyone else.

export const ZONE_REQUESTS_PAGE_SIZE = 20

/** Every zone, active or not, with how many communities it has. */
export async function getAdminZonesRequest() {
  const zones = await apiClient.get('/api/admin/zones')
  return Array.isArray(zones) ? zones : []
}

export const createZoneRequest = (zone) => apiClient.post('/api/admin/zones', zone)

/** Every field is sent; the slug stays. */
export const updateZoneRequest = (id, zone) => apiClient.put(`/api/admin/zones/${encodeURIComponent(id)}`, zone)

export const deleteZoneRequest = (id) => apiClient.delete(`/api/admin/zones/${encodeURIComponent(id)}`)

/** One page of pending requests, oldest first. `before` is the opaque nextBefore of the previous page. */
export async function getZoneRequestsRequest({ before, limit = ZONE_REQUESTS_PAGE_SIZE } = {}) {
  const params = new URLSearchParams({ limit: String(limit) })
  if (before) params.set('before', before)
  const page = await apiClient.get(`/api/admin/zone-requests?${params}`)
  return {
    items: Array.isArray(page?.items) ? page.items : [],
    nextBefore: page?.nextBefore ?? null,
  }
}

export const resolveZoneRequest = (id) =>
  apiClient.post(`/api/admin/zone-requests/${encodeURIComponent(id)}/resolve`, {})
