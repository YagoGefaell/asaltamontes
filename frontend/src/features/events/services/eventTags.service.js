import { apiClient } from '../../../lib/api-client.js'

/** T84 (D-066.6): the tags she can choose, in the order of the chips, as [{slug, name}]. */
export async function getEventTagsRequest() {
  const tags = await apiClient.get('/api/event-tags')
  return Array.isArray(tags) ? tags : []
}
