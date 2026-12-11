/**
 * T65b (D-053.5): the wall of a community is its posts and its past events, newest first, as one list. They come from two
 * endpoints (posts with an opaque cursor, events by page), so they are merged here: each call fills the buffer of a
 * source that ran out and hands out items while both sources can still tell which one is newer.
 *
 * Returns a `fetchPage(cursor)` for useCursorList: the cursor is the state of both sources (never sent to the API as is).
 * Items are `{ id, kind: 'post' | 'event', post | event, at }`; the id carries the kind, so a post and an event never clash.
 */
export function createWallFetcher(fetchPosts, fetchPastEvents) {
  return async (cursor) => {
    const posts = cursor ? { ...cursor.posts, buffer: [...cursor.posts.buffer] } : { buffer: [], next: null, done: false }
    const events = cursor ? { ...cursor.events, buffer: [...cursor.events.buffer] } : { buffer: [], page: 0, done: false }

    await Promise.all([
      !posts.done && posts.buffer.length === 0 && fetchPosts(posts.next).then(
        (page) => {
          posts.buffer = page.items.map((post) => ({ id: `post:${post.id}`, kind: 'post', post, at: post.createdAt }))
          posts.next = page.nextBefore
          posts.done = !page.nextBefore
        },
        (error) => {
          // 404: posts of a community she cannot see (private, or she was expelled, D-078): the wall has none
          if (error?.status !== 404) throw error
          posts.done = true
        },
      ),
      !events.done && events.buffer.length === 0 && fetchPastEvents(events.page).then((page) => {
        events.buffer = page.items.map((event) => ({ id: `event:${event.id}`, kind: 'event', event, at: event.startsAt }))
        events.page += 1
        events.done = !page.hasMore
      }),
    ])

    const items = []
    // A source with more to come must not run dry while the other goes on: its next item could be newer
    while ((posts.buffer.length > 0 || posts.done) && (events.buffer.length > 0 || events.done)
        && (posts.buffer.length > 0 || events.buffer.length > 0)) {
      const takePost = events.buffer.length === 0
        || (posts.buffer.length > 0 && Date.parse(posts.buffer[0].at) >= Date.parse(events.buffer[0].at))
      items.push((takePost ? posts : events).buffer.shift())
    }

    const more = posts.buffer.length > 0 || events.buffer.length > 0 || !posts.done || !events.done
    return { items, nextBefore: more ? { posts, events } : null }
  }
}
