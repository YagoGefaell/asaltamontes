import { apiClient } from '../../../lib/api-client.js'

/** One page of feedback, newest first (T25d). `status`: NEW | SEEN | undefined for all. `before` is the opaque nextBefore. */
export async function getAdminFeedbackRequest({ status, before, limit = 20 } = {}) {
  const params = new URLSearchParams({ limit: String(limit) })
  if (status) params.set('status', status)
  if (before) params.set('before', before)
  const page = await apiClient.get(`/api/admin/feedback?${params}`)
  return {
    items: Array.isArray(page?.items) ? page.items : [],
    hasMore: Boolean(page?.nextBefore),
    nextBefore: page?.nextBefore ?? null,
  }
}

export function markFeedbackSeenRequest(id) {
  return apiClient.post(`/api/admin/feedback/${encodeURIComponent(id)}/seen`)
}
