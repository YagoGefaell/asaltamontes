// Suggestions rows on Home (T29ax): interleaved between posts, and only once the feed has some body.
/** Fewer posts than this and the feed shows no suggestions rows at all. */
export const MIN_POSTS_FOR_ROWS = 6
/** The first row comes after this many posts. */
export const FIRST_ROW_AFTER = 3
/** From the second row on, one row after this many more posts (the spec allows 6-8). */
export const POSTS_BETWEEN_ROWS = 7

/**
 * Kind of row ("users" | "communities") to show after the post at `index` (0-based), or null.
 * Kinds alternate, users first. Rows are always POSTS_BETWEEN_ROWS posts apart, so never two in a row.
 * `available` says which kinds have content; if one is missing the other fills its turn.
 */
export function suggestionRowAfter(index, postCount, available) {
  if (postCount < MIN_POSTS_FOR_ROWS) return null
  const position = index + 1 - FIRST_ROW_AFTER
  if (position < 0 || position % POSTS_BETWEEN_ROWS !== 0) return null
  const usersTurn = (position / POSTS_BETWEEN_ROWS) % 2 === 0
  if (available.users && (usersTurn || !available.communities)) return 'users'
  return available.communities ? 'communities' : null
}
