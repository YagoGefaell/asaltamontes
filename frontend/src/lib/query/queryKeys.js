// T36: the keys of the data cache, in one place so an action can tell exactly what it changed (invalidations.js).
export const queryKeys = {
  me: () => ["me"],
  /** Profile of a user; usernames are case-insensitive, so the key is lower case. */
  user: (username) => ["users", String(username ?? "").toLowerCase()],
  /** Administration (T46c): service figures, the user list (per search and status) and one user's detail. */
  /** Explore (T53c): the mosaic of Buscar and its viewer share these pages. */
  explorePosts: () => ["explore", "posts"],
  adminStats: () => ["admin", "stats"],
  adminMetrics: () => ["admin", "metrics"],
  adminUsers: (filters) => ["admin", "users", "list", filters],
  adminUser: (username) => ["admin", "users", "detail", String(username ?? "").toLowerCase()],
};
