import { queryKeys } from "./queryKeys";

/**
 * T36 / D-031: what each action changes. An action refreshes every cached view it touches, so it shows everywhere at
 * once (a test checks the map). Each entry returns the query keys to invalidate.
 */
export const INVALIDATIONS = {
  /** Follow, ask to follow, unfollow or withdraw a request: her counters and the profile of the other one. */
  follow: (username) => [queryKeys.me(), queryKeys.user(username)],
  /** Editing her profile. */
  updateProfile: () => [queryKeys.me()],
  /** Lifting a suspension (T46c): the user list and the suspended count of the figures (her detail is set in place: a re-read would be audited again). */
  adminUnsuspend: () => [["admin", "users", "list"], queryKeys.adminStats()],
};

/** Invalidates what `action` touches; without a QueryClient (some tests) it does nothing. */
export function invalidate(queryClient, action, ...args) {
  if (!queryClient) return Promise.resolve();
  const keys = INVALIDATIONS[action]?.(...args) ?? [];
  return Promise.all(keys.map((queryKey) => queryClient.invalidateQueries({ queryKey })));
}
