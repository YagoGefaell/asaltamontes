import { apiClient } from '../../../lib/api-client.js'

export const POST_BODY_MAX = 2000
export const COMMENT_BODY_MAX = 1000
export const POST_MEDIA_MAX = 4

// Keeps status and retryAfter so the screens can tell 403/404/429 apart
async function call(request, fallback) {
  try {
    return await request()
  } catch (error) {
    const wrapped = new Error(error.message || fallback)
    wrapped.status = error.status
    wrapped.retryAfter = error.retryAfter
    wrapped.code = error.code
    wrapped.errors = error.errors
    throw wrapped
  }
}

function cursorQuery(name, cursor, limit) {
  const params = new URLSearchParams({ limit: String(limit) })
  if (cursor) params.set(name, cursor)
  return params.toString()
}

// Every list answers { items, nextBefore } (nextBefore is also the `after` of the comments)
const toPage = (response) => ({
  items: Array.isArray(response?.items) ? response.items : [],
  nextBefore: response?.nextBefore ?? null,
})

/** `communitySlug` null = on her own profile. `mediaIds` are the ids returned by POST /api/media (POST_IMAGE). */
export const createPostRequest = ({ communitySlug = null, body, mediaIds = [] }) =>
  call(() => apiClient.post('/api/posts', { communitySlug, body, mediaIds }), 'No se ha podido publicar')

export const getPostRequest = (id) =>
  call(() => apiClient.get(`/api/posts/${encodeURIComponent(id)}`), 'No se ha podido cargar la publicación')

export const deletePostRequest = (id) =>
  call(() => apiClient.delete(`/api/posts/${encodeURIComponent(id)}`), 'No se ha podido eliminar la publicación')

export const getCommunityPostsRequest = (slug, before = null, limit = 10) =>
  call(() => apiClient.get(`/api/communities/${encodeURIComponent(slug)}/posts?${cursorQuery('before', before, limit)}`), 'No se han podido cargar las publicaciones')
    .then(toPage)

export const getUserPostsRequest = (username, before = null, limit = 10) =>
  call(() => apiClient.get(`/api/users/${encodeURIComponent(username)}/posts?${cursorQuery('before', before, limit)}`), 'No se han podido cargar las publicaciones')
    .then(toPage)

/** Key of an event card of the feed: the same event can come twice, published and «Mañana». */
export const feedEventKey = (card) => `event:${card.event.id}:${card.kind}`

/**
 * T59c: the event cards (`events`, each with its `at`) go among the posts, newest first. The server sends the cards of
 * the span of time the page of posts covers, so a page is merged on its own. A card is `{ id, feedEvent }`.
 */
export function mergeFeedPage(response) {
  const page = toPage(response)
  const cards = (Array.isArray(response?.events) ? response.events : [])
    .filter((card) => card?.event?.id)
    .map((card) => ({ id: feedEventKey(card), feedEvent: card }))
  if (cards.length === 0) return page
  const items = []
  let next = 0
  for (const post of page.items) {
    while (next < cards.length && Date.parse(cards[next].feedEvent.at) >= Date.parse(post.createdAt)) items.push(cards[next++])
    items.push(post)
  }
  return { ...page, items: [...items, ...cards.slice(next)] }
}

/** Home: posts of her communities and of the people she follows, newest first, with the cards of their events (T59c). */
export const getFeedRequest = (before = null, limit = 10) =>
  call(() => apiClient.get(`/api/feed?${cursorQuery('before', before, limit)}`), 'No se ha podido cargar el inicio')
    .then(mergeFeedPage)

/** Search grid: posts with a photo to discover what she does not follow. */
export const getExplorePostsRequest = (before = null, limit = 21) =>
  call(() => apiClient.get(`/api/explore/posts?${cursorQuery('before', before, limit)}`), 'No se han podido cargar las publicaciones')
    .then(toPage)

/** T50b: like or unlike a comment. Idempotent; both answer { likedByMe, likeCount } as they are after the call. */
export const likeCommentRequest = (postId, commentId) =>
  call(() => apiClient.put(`/api/posts/${encodeURIComponent(postId)}/comments/${encodeURIComponent(commentId)}/like`, {}),
    'No se ha podido dar me gusta')

export const unlikeCommentRequest = (postId, commentId) =>
  call(() => apiClient.delete(`/api/posts/${encodeURIComponent(postId)}/comments/${encodeURIComponent(commentId)}/like`),
    'No se ha podido quitar el me gusta')

/** Idempotent: both answer { likedByMe, likeCount } as they are after the call. */
export const likePostRequest = (id) =>
  call(() => apiClient.put(`/api/posts/${encodeURIComponent(id)}/like`, {}), 'No se ha podido dar me gusta')

export const unlikePostRequest = (id) =>
  call(() => apiClient.delete(`/api/posts/${encodeURIComponent(id)}/like`), 'No se ha podido quitar el me gusta')

/** Oldest first; `after` is the nextBefore of the previous page. */
export const getCommentsRequest = (id, after = null, limit = 20) =>
  call(() => apiClient.get(`/api/posts/${encodeURIComponent(id)}/comments?${cursorQuery('after', after, limit)}`), 'No se han podido cargar los comentarios')
    .then(toPage)

export const createCommentRequest = (id, body) =>
  call(() => apiClient.post(`/api/posts/${encodeURIComponent(id)}/comments`, { body }), 'No se ha podido comentar')

export const deleteCommentRequest = (id, commentId) =>
  call(() => apiClient.delete(`/api/posts/${encodeURIComponent(id)}/comments/${encodeURIComponent(commentId)}`), 'No se ha podido eliminar el comentario')
