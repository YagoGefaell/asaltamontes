/** Types the API accepts (T23b); the screen sends users home when it gets another one. */
export const REPORT_TARGET_TYPES = ['USER', 'MESSAGE', 'POST', 'COMMENT', 'EVENT', 'COMMUNITY']

/** Route of the report screen (T23b2). `target`: username (USER), slug (COMMUNITY) or public uuid. */
export const reportPath = (targetType, target) =>
  `/report?${new URLSearchParams({ type: targetType, target })}`
