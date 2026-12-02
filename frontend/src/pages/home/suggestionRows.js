// Rows interleaved in the feed of Home (T29ax): suggestions of users and communities and, since T59b (Yago in PR 405),
// «Próximas cerca de ti». Between posts, never two in a row, and only once the feed has some body.
/** Fewer posts than this and the feed shows no suggestions rows (upcoming events still get their place, see below). */
export const MIN_POSTS_FOR_ROWS = 6
/** The first row comes after this many posts. */
export const FIRST_ROW_AFTER = 3
/** From the second row on, one row after this many more posts (the spec allows 6-8). */
export const POSTS_BETWEEN_ROWS = 7
/** Order of the turns: the events near her first, they are what Home is for (V-1). */
const KINDS = ['events', 'users', 'communities']

/**
 * Kind of row ("events" | "users" | "communities") to show after the post at `index` (0-based), or null.
 * The kinds that have content (`available`) take turns, in KINDS order; rows are always POSTS_BETWEEN_ROWS posts apart.
 * A short feed has no suggestions, but the upcoming events still show, after the 3rd post or after the last one.
 */
export function suggestionRowAfter(index, postCount, available) {
  if (postCount < MIN_POSTS_FOR_ROWS) {
    return available.events && index === Math.min(FIRST_ROW_AFTER, postCount) - 1 ? 'events' : null
  }
  const position = index + 1 - FIRST_ROW_AFTER
  if (position < 0 || position % POSTS_BETWEEN_ROWS !== 0) return null
  const kinds = KINDS.filter((kind) => available[kind])
  return kinds.length ? kinds[(position / POSTS_BETWEEN_ROWS) % kinds.length] : null
}
