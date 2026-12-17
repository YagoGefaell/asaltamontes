import { apiClient } from '../../../lib/api-client.js'

export const ADMIN_REPORTS_PAGE_SIZE = 20

/** One page of the moderation queue (T23c1). `before` is the opaque nextBefore of the previous page. */
export async function getAdminReportsRequest({ status, type, before, limit = ADMIN_REPORTS_PAGE_SIZE } = {}) {
  const params = new URLSearchParams({ limit: String(limit) })
  if (status) params.set('status', status)
  if (type) params.set('type', type)
  if (before) params.set('before', before)
  const page = await apiClient.get(`/api/admin/reports?${params}`)
  return {
    items: Array.isArray(page?.items) ? page.items : [],
    hasMore: Boolean(page?.nextBefore),
    nextBefore: page?.nextBefore ?? null,
  }
}

export function getAdminReportRequest(id) {
  return apiClient.get(`/api/admin/reports/${encodeURIComponent(id)}`)
}

/** Closes only this report. The note is for the record: it is never shown to the reporter or the reported. */
export function dismissReportRequest(id, resolution) {
  return apiClient.post(`/api/admin/reports/${encodeURIComponent(id)}/dismiss`, { resolution: resolution || null })
}

/** Removes the reported content and closes every open report on it. */
export function removeReportedContentRequest(id, resolution) {
  return apiClient.post(`/api/admin/reports/${encodeURIComponent(id)}/remove-content`, { resolution: resolution || null })
}

/** Suspends the reported account (or the author of the reported content) and closes the report. `days` 1-3650 or `permanent`. */
export function suspendReportedUserRequest(id, { days, permanent }, resolution) {
  return apiClient.post(`/api/admin/reports/${encodeURIComponent(id)}/suspend-user`, {
    days: permanent ? null : days,
    permanent: Boolean(permanent),
    resolution: resolution || null,
  })
}

// ---------------- INVITATIONS (T25a/b, ADMIN only) ----------------
/** One page of invitation codes, newest first. Never contains the code itself. */
export async function getAdminInvitesRequest({ before, limit = 20 } = {}) {
  const params = new URLSearchParams({ limit: String(limit) })
  if (before) params.set('before', before)
  const page = await apiClient.get(`/api/admin/invites?${params}`)
  return {
    items: Array.isArray(page?.items) ? page.items : [],
    hasMore: Boolean(page?.nextBefore),
    nextBefore: page?.nextBefore ?? null,
  }
}

/** Creates a code. The answer is the only time the plain `code` is ever returned. */
export function createInviteRequest({ maxUses, expiresInDays, note }) {
  return apiClient.post('/api/admin/invites', {
    maxUses,
    expiresInDays: expiresInDays || null,
    note: note?.trim() || null,
  })
}

export function revokeInviteRequest(id) {
  return apiClient.post(`/api/admin/invites/${encodeURIComponent(id)}/revoke`)
}

// ---------------- SERVICE STATUS AND USERS (T46a/b/c, ADMIN only) ----------------
/** Aggregated figures of the service (cached 5 min by the server; `generatedAt` says when). */
export function getAdminStatsRequest() {
  return apiClient.get('/api/admin/stats')
}

/** Product metrics of the last 12 weeks (T69c), absolute numbers per city. Cached 5 min by the server. */
export function getAdminMetricsRequest() {
  return apiClient.get('/api/admin/metrics')
}

/** V-6 (T69c): marks a post as «Duplica una quedada» (`duplicates` true) or takes the mark away. */
export function setPostDuplicatesEventRequest(postId, duplicates) {
  const path = `/api/admin/posts/${encodeURIComponent(postId)}/duplicates-event`
  return duplicates ? apiClient.put(path) : apiClient.delete(path)
}

/**
 * One page of users, newest first. Rows never carry the email. `cursor` is the opaque nextBefore of the previous page.
 * A POST so the search text stays out of every access log (D-044).
 */
export async function getAdminUsersRequest({ q, status, cursor } = {}) {
  const page = await apiClient.post('/api/admin/users/search', {
    q: q || null,
    status: status || null,
    cursor: cursor || null,
  })
  return {
    items: Array.isArray(page?.items) ? page.items : [],
    nextBefore: page?.nextBefore ?? null,
  }
}

/** One user's detail, with her email. Every successful read is written to the audit log by the server. */
export function getAdminUserRequest(username) {
  return apiClient.get(`/api/admin/users/${encodeURIComponent(username)}`)
}

/** Suspends from the user detail, without a report (D-044). ADMIN only. */
export function suspendUserRequest(username, { days, permanent }, resolution) {
  return apiClient.post(`/api/admin/users/${encodeURIComponent(username)}/suspend`, {
    days: permanent ? null : days,
    permanent: Boolean(permanent),
    resolution: resolution || null,
  })
}

/** Lifts a suspension. */
export function unsuspendUserRequest(username) {
  return apiClient.post(`/api/admin/users/${encodeURIComponent(username)}/unsuspend`)
}

/** T77: gives the ✓ to an account (ADMIN only, audited). */
export function verifyUserRequest(username) {
  return apiClient.post(`/api/admin/users/${encodeURIComponent(username)}/verify`)
}

/** T77: takes the ✓ away. */
export function unverifyUserRequest(username) {
  return apiClient.post(`/api/admin/users/${encodeURIComponent(username)}/unverify`)
}
