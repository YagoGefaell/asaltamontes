import { apiClient } from '../../../lib/api-client.js'

// Queue of requests for the seal «Verificada» (T33b). ADMIN only: the backend answers 403 to anyone else.

export const VERIFICATIONS_PAGE_SIZE = 20

/** One page of pending requests, oldest first. `before` is the opaque nextBefore of the previous page. */
export async function getVerificationRequestsRequest({ before, limit = VERIFICATIONS_PAGE_SIZE } = {}) {
  const params = new URLSearchParams({ limit: String(limit) })
  if (before) params.set('before', before)
  const page = await apiClient.get(`/api/admin/verification-requests?${params}`)
  return {
    items: Array.isArray(page?.items) ? page.items : [],
    hasMore: Boolean(page?.nextBefore),
    nextBefore: page?.nextBefore ?? null,
  }
}

export const approveVerificationRequest = (id) =>
  apiClient.post(`/api/admin/verification-requests/${encodeURIComponent(id)}/approve`, {})

export const rejectVerificationRequest = (id, note) =>
  apiClient.post(`/api/admin/verification-requests/${encodeURIComponent(id)}/reject`, { note: note.trim() })

/** T75: renames a community; the seal stays. */
export const renameCommunityRequest = (slug, name) =>
  apiClient.patch(`/api/admin/communities/${encodeURIComponent(slug)}/name`, { name })

/** Removes the seal by hand (a mistaken approval). */
export const unverifyCommunityRequest = (slug) =>
  apiClient.post(`/api/admin/communities/${encodeURIComponent(slug)}/unverify`, {})

/** T66: what merging `fromSlug` into `keepSlug` would move, in numbers. Changes nothing. */
export const getMergePreviewRequest = (keepSlug, fromSlug) =>
  apiClient.get(`/api/admin/communities/${encodeURIComponent(keepSlug)}/merge-preview?${new URLSearchParams({ fromSlug })}`)

/** T66: merges `fromSlug` into `keepSlug`, irreversibly. With `newName` the kept one takes it and keeps its seal. */
export const mergeCommunitiesRequest = (keepSlug, fromSlug, newName) =>
  apiClient.post(`/api/admin/communities/${encodeURIComponent(keepSlug)}/merge`, newName ? { fromSlug, newName } : { fromSlug })
