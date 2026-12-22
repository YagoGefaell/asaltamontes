import { useMemo } from "react";
import { useInfiniteQuery, useQueryClient } from "@tanstack/react-query";
import { STALE } from "../../../lib/query/queryClient.js";
import { queryKeys } from "../../../lib/query/queryKeys.js";
import { getExplorePostsRequest } from "../../posts/services/posts.service";

/**
 * The posts of Explore (T53c), shared by the mosaic in Buscar and the viewer: one cache, so opening a post never asks
 * again for what is loaded, and what the viewer loads at its end is in the mosaic when she goes back.
 */
export function useExplorePosts() {
  const queryClient = useQueryClient();
  const query = useInfiniteQuery({
    queryKey: queryKeys.explorePosts(),
    queryFn: ({ pageParam }) => getExplorePostsRequest(pageParam),
    initialPageParam: null,
    getNextPageParam: (last) => last.nextBefore ?? undefined,
    staleTime: STALE.explorePosts,
  });
  // A post may come twice if the list changed between pages: the first one stays
  const items = useMemo(() => {
    const seen = new Set();
    return (query.data?.pages ?? []).flatMap((page) => page.items).filter((post) => !seen.has(post.id) && seen.add(post.id));
  }, [query.data]);
  return {
    items,
    loading: query.isPending,
    loadingMore: query.isFetchingNextPage,
    error: query.error,
    hasMore: Boolean(query.hasNextPage),
    loadMore: () => (query.hasNextPage && !query.isFetchingNextPage ? query.fetchNextPage() : undefined),
    reload: () => query.refetch(),
    // A like or a comment in the viewer stays in the cache (BUG-221): same place, nothing asked again, same freshness
    updatePost: (id, update) =>
      queryClient.setQueryData(
        queryKeys.explorePosts(),
        (data) => data && {
          ...data,
          pages: data.pages.map((page) => ({ ...page, items: page.items.map((post) => (post.id === id ? update(post) : post)) })),
        },
        { updatedAt: query.dataUpdatedAt },
      ),
  };
}
