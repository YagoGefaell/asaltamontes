import { apiClient } from '../../../lib/api-client.js'

export const FEEDBACK_MAX = 2000

export const FEEDBACK_CATEGORIES = [
  { value: 'BUG', label: 'Algo no funciona' },
  { value: 'IDEA', label: 'Una idea' },
  { value: 'OTRO', label: 'Otra cosa' },
]

/**
 * Sends feedback (T25d). `pageUrl` is only the path of the current page: no query and no fragment, so nothing
 * private (tokens, search terms) travels with it. The caller may pass the origin screen (the feedback page itself
 * is not informative); otherwise the current path is used. Keeps status and retryAfter so the sheet can tell 429 apart.
 */
export async function sendFeedbackRequest({ category, message, pageUrl }) {
  try {
    return await apiClient.post('/api/feedback', {
      category,
      message: message.trim(),
      pageUrl: pageUrl ?? window.location.pathname,
    })
  } catch (error) {
    const wrapped = new Error(error.message || 'No se ha podido enviar el comentario')
    wrapped.status = error.status
    wrapped.retryAfter = error.retryAfter
    wrapped.code = error.code
    throw wrapped
  }
}
