import { apiClient } from '../../../lib/api-client.js'
import i18n from '../../../i18n/index.js'

/** T89: photos per person and event, as the server (EventPhotoService.MAX_PHOTOS_PER_PERSON). */
export const EVENT_PHOTOS_MAX = 10
export const EVENT_PHOTOS_PAGE_SIZE = 20

const base = (eventId) => `/api/events/${encodeURIComponent(eventId)}`

/** The gallery of an event, for one who went: `{ items: [{ id, urls, mine, createdAt }], hasMore, page }`. */
export async function getEventPhotosRequest(eventId, { page = 0, size = EVENT_PHOTOS_PAGE_SIZE } = {}) {
  try {
    const params = new URLSearchParams({ page: String(page), size: String(size) })
    const response = await apiClient.get(`${base(eventId)}/photos?${params}`)
    return {
      items: Array.isArray(response?.content) ? response.content : [],
      hasMore: response?.last === false,
      page: Number.isInteger(response?.number) ? response.number : page,
    }
  } catch (error) {
    throw new Error(error.message || i18n.t('serviceErrors.eventPhotos.list'))
  }
}

/** Links an upload of hers (POST /api/media, purpose EVENT_PHOTO) to the event. Returns the photo. 409: she has the most. */
export async function addEventPhotoRequest(eventId, mediaId) {
  try {
    return await apiClient.post(`${base(eventId)}/photos`, { mediaId })
  } catch (error) {
    throw Object.assign(new Error(error.message || i18n.t('serviceErrors.eventPhotos.add')), { status: error.status })
  }
}

export async function deleteEventPhotoRequest(eventId, photoId) {
  try {
    await apiClient.delete(`${base(eventId)}/photos/${encodeURIComponent(photoId)}`)
  } catch (error) {
    throw new Error(error.message || i18n.t('serviceErrors.eventPhotos.delete'))
  }
}

/** What the «Recuerdo» card shows (no title, no names). The error keeps its status: 403 is «she did not go». */
export async function getEventMemoryRequest(eventId) {
  try {
    return await apiClient.get(`${base(eventId)}/memory`)
  } catch (error) {
    throw Object.assign(new Error(error.message || i18n.t('serviceErrors.eventPhotos.memory')), { status: error.status })
  }
}
