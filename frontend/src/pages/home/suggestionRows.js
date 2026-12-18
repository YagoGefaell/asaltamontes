// Rows interleaved in the feed of Home (T29ax): suggestions of users and communities. Between posts, never two in a
// row, and only once the feed has some body. «Próximas cerca de ti» is not one of them: since T102 it opens Home.
/** Fewer posts than this and the feed shows no suggestions rows. */
export const MIN_POSTS_FOR_ROWS = 6
/** The first row comes after this many posts. */
export const FIRST_ROW_AFTER = 3
/** From the second row on, one row after this many more posts (the spec allows 6-8). */
export const POSTS_BETWEEN_ROWS = 7
/** Order of the turns. */
const KINDS = ['users', 'communities']

/**
 * Kind of row ("users" | "communities") to show after the post at `index` (0-based), or null.
 * The kinds that have content (`available`) take turns, in KINDS order; rows are always POSTS_BETWEEN_ROWS posts apart.
 */
export function suggestionRowAfter(index, postCount, available) {
  if (postCount < MIN_POSTS_FOR_ROWS) return null
  const position = index + 1 - FIRST_ROW_AFTER
  if (position < 0 || position % POSTS_BETWEEN_ROWS !== 0) return null
  const kinds = KINDS.filter((kind) => available[kind])
  return kinds.length ? kinds[(position / POSTS_BETWEEN_ROWS) % kinds.length] : null
}
