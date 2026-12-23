import { apiClient } from '../../../lib/api-client.js'
import i18n from '../../../i18n/index.js'

// ---------------- LOAD USER INFORMATION ----------------
export async function getMeRequest() {
  try {
    const userData = await apiClient.get('/api/users/me')
    return userData
  } catch (error) {
    if (error.status === 401 || error.status === 403) {
      return null
    }
    throw new Error(i18n.t('serviceErrors.users.me'))
  }
}

// ---------------- UPDATE USER PROFILE ----------------
export async function updateUserProfileRequest(profileData) {
  try {
    const updatedData = await apiClient.patch('/api/users/me', profileData)
    return updatedData
  } catch (error) {
    // BUG-197: keep the status and the errors by field, so the form can show them under each field
    const failure = new Error(error.message || i18n.t('serviceErrors.users.update'))
    failure.status = error.status
    failure.errors = error.errors
    throw failure
  }
}

/**
 * Her zone (T59a, D-055): a city and its centre, never her real position. Private: only used inside to recommend.
 * Returns her own profile with homeZone.
 */
export async function setHomeZoneRequest({ city, latitude, longitude }) {
  try {
    return await apiClient.put('/api/users/me/zone', { city, latitude, longitude })
  } catch (error) {
    throw new Error(error.message || i18n.t('serviceErrors.users.zone'))
  }
}

/** Forgets her zone, city included (T59a). */
export async function clearHomeZoneRequest() {
  await apiClient.delete('/api/users/me/zone')
}

/** «Primeros pasos» on Home (T86a): { visible, zone, community, event }. */
export async function getFirstStepsRequest() {
  return await apiClient.get('/api/users/me/first-steps')
}

/** She closed «Primeros pasos»: remembered on the server, so it does not come back on another device. */
export async function dismissFirstStepsRequest() {
  await apiClient.delete('/api/users/me/first-steps')
}

export async function getUsersByUsername(query) {
  try {
    const pagedUsers = await apiClient.get(`/api/users/search?query=${encodeURIComponent(String(query ?? '').trim())}`)
    return pagedUsers.content || []
  } catch (error) {
    throw new Error(error.message || i18n.t('serviceErrors.users.search'))
  }
}

// ---------------- GET ALL USERS WITH PAGINATION ----------------
export async function getAllUsersRequest(page = 0, size = 20, query = "") {
  try {
    let url = `/api/users/search?page=${page}&size=${size}`
    if (query && query.trim()) {
      url += `&query=${encodeURIComponent(query.trim())}`
    }
    const result = await apiClient.get(url)
    return result // Return the full Page object
  } catch (error) {
    throw new Error(error.message || i18n.t('serviceErrors.users.list'))
  }
}

// ---------------- GET USER BY USERNAME ----------------
export async function getUserByUsername(username) {
  try {
    const user = await apiClient.get(`/api/users/${username}`)
    return user
  } catch (error) {
    if (error.status === 404) {
      throw new Error(i18n.t('serviceErrors.users.notFound'))
    }
    throw new Error(error.message || i18n.t('serviceErrors.users.get'))
  }
}

// ---------------- RECOMMENDED USERS TO FOLLOW (T32) ----------------
// One page of users she could follow, best first: { items, nextBefore } (opaque cursor)
export async function getRecommendedUsersRequest({ cursor = null, limit = 10 } = {}) {
  const params = new URLSearchParams({ limit: String(limit) })
  if (cursor) params.set('cursor', cursor)
  try {
    const response = await apiClient.get(`/api/recommendations/users?${params}`)
    return {
      items: Array.isArray(response?.items) ? response.items : [],
      nextBefore: response?.nextBefore ?? null,
    }
  } catch (error) {
    throw new Error(error?.message || i18n.t('serviceErrors.users.recommended'))
  }
}

// ---------------- FOLLOW / UNFOLLOW USERS ----------------
export async function followUserRequest(username) {
  try {
    const result = await apiClient.post(`/api/users/follow/${username}`)
    return result
  } catch {
    throw i18n.t('serviceErrors.users.follow')
  }
}

// ---------------- FOLLOW REQUESTS OF A PRIVATE PROFILE (T23a) ----------------
// decision: 'approve' | 'reject'. Resolves true when decided, false when there was nothing to decide (404).
export async function decideFollowRequest(username, decision) {
  try {
    await apiClient.post(`/api/users/me/follow-requests/${encodeURIComponent(username)}/${decision}`)
    return true
  } catch (error) {
    // 404: already decided or withdrawn
    if (error.status === 404) return false
    throw new Error(error.message || i18n.t('serviceErrors.users.action'))
  }
}

// Pending requests to follow my private profile, newest first: a page with `totalElements` (T40b)
export async function getFollowRequestsRequest(page = 0, size = 20) {
  try {
    return await apiClient.get(`/api/users/me/follow-requests?page=${page}&size=${size}`)
  } catch (error) {
    throw new Error(error.message || i18n.t('serviceErrors.users.requests'))
  }
}

export async function unfollowUserRequest(username) {
  try {
    const result = await apiClient.delete(`/api/users/follow/${username}`)
    return result
  } catch {
    throw i18n.t('serviceErrors.users.unfollow')
  }
}

// ---------------- GET FOLLOWERS / FOLLOWING ----------------
export async function getFollowingRequest(username = null, page = 0, size = 20) {
  try {
    if (!username) {
      const following = await apiClient.get(`/api/users/following?page=${page}&size=${size}`)
      return following
    }
    const following = await apiClient.get(`/api/users/following/${username}?page=${page}&size=${size}`)
    return following
  } catch (error) {
    throw new Error(error.message || i18n.t('serviceErrors.users.following'))
  }
}

export async function getFollowersRequest(username = null, page = 0, size = 20) {
  try {
    if (!username) {
      const followers = await apiClient.get(`/api/users/followers?page=${page}&size=${size}`)
      return followers
    }
    const followers = await apiClient.get(`/api/users/followers/${username}?page=${page}&size=${size}`)
    return followers
  } catch (error) {
    throw new Error(error.message || i18n.t('serviceErrors.users.followers'))
  }
}

// ---------------- BLOCKS (T13) ----------------
export async function blockUserRequest(username) {
  try {
    await apiClient.post(`/api/users/${encodeURIComponent(username)}/block`)
  } catch (error) {
    throw new Error(error.message || i18n.t('serviceErrors.users.block'))
  }
}

export async function unblockUserRequest(username) {
  try {
    await apiClient.delete(`/api/users/${encodeURIComponent(username)}/block`)
  } catch (error) {
    throw new Error(error.message || i18n.t('serviceErrors.users.unblock'))
  }
}

// One page of the users I blocked (Spring page: { content, last, ... })
export async function getBlockedUsersRequest(page = 0, size = 20) {
  try {
    return await apiClient.get(`/api/users/me/blocks?page=${page}&size=${size}`)
  } catch (error) {
    throw new Error(error.message || i18n.t('serviceErrors.users.blocked'))
  }
}

// ---------------- EXPORT MY DATA (T24d2) ----------------
/** Downloads the JSON with her own data (needs the access token, so no plain link). Returns a Blob. */
export function exportMyDataRequest() {
  return apiClient.get("/api/users/me/export", { responseType: "blob" })
}
