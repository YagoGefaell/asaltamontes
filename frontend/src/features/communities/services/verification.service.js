import { apiClient } from '../../../lib/api-client.js'

// Seal «Verificada» (T33), owner side. Errors keep status/message from the API
// (409: pending, already verified or cooldown; 429: daily limit).
const path = (slug) => `/api/communities/${encodeURIComponent(slug)}/verification-request`

/** Her last request for the seal, or null when she never asked (204). */
export async function getVerificationRequestRequest(slug) {
  return (await apiClient.get(path(slug))) || null
}

export function requestVerificationRequest(slug, { reason, link }) {
  return apiClient.post(path(slug), { reason: reason.trim(), link: link?.trim() || null })
}
