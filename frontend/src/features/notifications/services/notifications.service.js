import { apiClient } from '../../../lib/api-client.js'

export const NOTIFICATIONS_PAGE_SIZE = 20

/** One page, newest first. `before` is the opaque nextBefore of the previous page (T18). */
export async function getNotificationsRequest({ before, limit = NOTIFICATIONS_PAGE_SIZE } = {}) {
  const params = new URLSearchParams({ limit: String(limit) })
  if (before) params.set('before', before)
  const page = await apiClient.get(`/api/notifications?${params}`)
  return {
    items: Array.isArray(page?.items) ? page.items : [],
    hasMore: page?.hasMore === true,
    nextBefore: page?.nextBefore ?? null,
  }
}

export async function getUnreadCountRequest() {
  const result = await apiClient.get('/api/notifications/unread-count')
  return Number.isFinite(result?.count) ? result.count : 0
}

/** At most 50 ids per request (the API rejects more). */
export function markNotificationsReadRequest(ids) {
  return apiClient.post('/api/notifications/read', { ids })
}

export function markAllNotificationsReadRequest() {
  return apiClient.post('/api/notifications/read', { all: true })
}

/**
 * `{ types: { NEW_FOLLOWER: true, ... }, chatMessages, pushPreview }`: every type is enabled unless switched off;
 * `chatMessages` is push for chat messages and `pushPreview` whether the lock screen shows the start of the message (T42d).
 */
export async function getNotificationPreferencesRequest() {
  return normalizePreferences(await apiClient.get('/api/notifications/preferences'))
}

/** Only what is given changes: `{ types: { NEW_FOLLOWER: false } }`, `{ chatMessages: false }`, `{ pushPreview: false }`. */
export async function updateNotificationPreferencesRequest(changes) {
  return normalizePreferences(await apiClient.patch('/api/notifications/preferences', changes))
}

function normalizePreferences(result) {
  return {
    types: result?.types ?? {},
    chatMessages: result?.chatMessages !== false,
    pushPreview: result?.pushPreview !== false,
  }
}
