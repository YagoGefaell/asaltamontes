import { apiClient } from '../../../lib/api-client.js'

// Panel: the list of zones (T82, D-081). ADMIN only: the backend answers 403 to anyone else.

/** Every zone, active or not, with how many communities it has. */
export async function getAdminZonesRequest() {
  const zones = await apiClient.get('/api/admin/zones')
  return Array.isArray(zones) ? zones : []
}

export const createZoneRequest = (zone) => apiClient.post('/api/admin/zones', zone)

/** Every field is sent; the slug stays. */
export const updateZoneRequest = (id, zone) => apiClient.put(`/api/admin/zones/${encodeURIComponent(id)}`, zone)

export const deleteZoneRequest = (id) => apiClient.delete(`/api/admin/zones/${encodeURIComponent(id)}`)
