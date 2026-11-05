// T36: the keys of the data cache, in one place so an action can tell exactly what it changed (invalidations.js).
export const queryKeys = {
  me: () => ["me"],
  /** Profile of a user; usernames are case-insensitive, so the key is lower case. */
  user: (username) => ["users", String(username ?? "").toLowerCase()],
};
