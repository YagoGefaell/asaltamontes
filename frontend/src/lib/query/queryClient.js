import { QueryClient } from "@tanstack/react-query";

// T36 / D-031: one data cache for the whole app. What changes often (feed, notifications, chats) is asked again every
// time a screen opens (staleTime 0, the default); what changes little gives its own staleTime in its query (STALE).
// The cache never hides new content: a stale query shows what it had and refreshes in the background.
export const STALE = {
  /** Her own profile: it only changes when she edits it or follows someone (the invalidation map refreshes it). */
  me: 5 * 60 * 1000,
  /** Somebody else's profile: counters and follow state may move, so not for long. */
  profile: 30 * 1000,
  /** Service figures (T46c): the server caches them 5 min, so at most 1 min here. */
  adminStats: 60 * 1000,
  adminMetrics: 5 * 60 * 1000,
  /** Explore (T53c): opening the viewer from the mosaic (or going back) must not refetch, or the order would move under her. */
  explorePosts: 5 * 60 * 1000,
};

export function createQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: {
        retry: 1,
        refetchOnWindowFocus: true,
        refetchOnReconnect: true,
      },
    },
  });
}
