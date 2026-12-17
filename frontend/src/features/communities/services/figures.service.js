import { apiClient } from '../../../lib/api-client.js'

/** «Cifras de la comunidad» (T69c-2): weekly counts of a verified community, only for its captains (403 to the rest). */
export function getCommunityFiguresRequest(slug) {
  return apiClient.get(`/api/communities/${encodeURIComponent(slug)}/figures`)
}
