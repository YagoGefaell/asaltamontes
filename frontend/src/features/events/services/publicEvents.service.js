import { apiClient } from '../../../lib/api-client.js'

/** T60a/b: a public event without a session (only published and public ones; 404 otherwise). */
export async function getPublicEventRequest(eventId) {
  return apiClient.get(`/api/public/events/${encodeURIComponent(eventId)}`)
}
