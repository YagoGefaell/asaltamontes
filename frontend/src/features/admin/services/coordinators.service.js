import { apiClient } from '../../../lib/api-client.js'

// T76 (D-061, D-077): the captains of verified communities, from the panel. ADMIN only: the backend answers 403 to
// anyone else.

export const COORDINATORS_PAGE_SIZE = 20

const base = (slug) => `/api/admin/communities/${encodeURIComponent(slug)}`

function page(result) {
  return {
    items: Array.isArray(result?.items) ? result.items : [],
    nextBefore: result?.nextBefore ?? null,
  }
}

function query(before, limit) {
  const params = new URLSearchParams({ limit: String(limit) })
  if (before) params.set('before', before)
  return params
}

/** { slug, name, verified, ownerRuleMet, captains: [{ username, fullName, profilePictureUrl, role, designated, association }] } */
export const getCaptainsRequest = (slug) => apiClient.get(`${base(slug)}/captains`)

/** A member becomes a moderator; a captain keeps her role. Either way, designated by the direction. */
export const designateCaptainRequest = (slug, username) =>
  apiClient.post(`${base(slug)}/captains`, { username: username.trim().replace(/^@/, '') })

/** A moderator goes back to plain member. */
export const removeCaptainRequest = (slug, username) =>
  apiClient.delete(`${base(slug)}/captains/${encodeURIComponent(username)}`)

/** The ownership goes to her; the seal stays. */
export const transferOwnershipRequest = (slug, username) =>
  apiClient.put(`${base(slug)}/owner`, { username })

/** Changes of role made by the captains themselves, newest first. */
export async function getRoleLogRequest(slug, { before, limit = COORDINATORS_PAGE_SIZE } = {}) {
  return page(await apiClient.get(`${base(slug)}/role-log?${query(before, limit)}`))
}

/** Verified communities whose owner is neither the association's account nor a designated coordinator. */
export async function getOwnerRuleWarningsRequest({ before, limit = COORDINATORS_PAGE_SIZE } = {}) {
  return page(await apiClient.get(`/api/admin/communities/owner-rule-warnings?${query(before, limit)}`))
}
