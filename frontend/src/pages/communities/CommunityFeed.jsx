import { useMemo } from "react";
import Button from "../../shared/forms/Button";
import EmptyNote from "../../shared/ui/EmptyNote";
import Skeleton from "../../shared/ui/Skeleton";
import LoadMore from "../../shared/ui/LoadMore";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import PostCard from "../../features/posts/components/PostCard";
import { getCommunityPostsRequest } from "../../features/posts/services/posts.service";
import { useCursorList } from "../../features/communities/hooks/useCursorList";
import { isStaff } from "../../features/communities/utils/communityErrors";
import { useTranslation } from "react-i18next";

/**
 * The wall: posts of the captains (signed by the community, D-032), newest first. The past events have their own strip
 * above, «Últimas quedadas» (Yago, PR 456).
 */
function CommunityWall({ community }) {
  const { t } = useTranslation();
  const slug = community.slug || community.name;
  const fetchPage = useMemo(
    () => (before) => getCommunityPostsRequest(slug, before).catch((error) => {
      // 404: posts of a community she cannot see (private, or she was expelled, D-078): the wall has none
      if (error?.status === 404) return { items: [], nextBefore: null };
      throw error;
    }),
    [slug],
  );
  const { items, loading, loadingMore, error, hasMore, loadMore, reload, removeItem } = useCursorList(fetchPage);

  if (loading) {
    return (
      <div className="pf-skeletons" data-testid="wall-skeleton">
        <Skeleton height="220px" />
      </div>
    );
  }
  if (error && items.length === 0) {
    return (
      <div className="pf-error" role="alert">
        <p>{error.message || t("community.wallError")}</p>
        <Button variant="outline" size="small" onClick={reload}>{t("offline.retry")}</Button>
      </div>
    );
  }
  return (
    <>
      {/* Empty: only the captains, who can do something about it, get a line (DESIGN §4: nothing empty for the rest) */}
      {items.length === 0 && isStaff(community.role) && (
        <EmptyNote
          text={t("community.noPosts")}
          actionLabel={t("community.firstPost")}
          to={`/posts/new?community=${encodeURIComponent(slug)}`}
        />
      )}
      {items.map((post) => (
        <PostCard key={post.id} post={post} onDeleted={(deleted) => removeItem((it) => it.id === deleted.id)} />
      ))}
      <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="pf-more" />
    </>
  );
}

/**
 * T65b (D-053.5): one list under the header, no tabs nor filters. First the upcoming events by date (the next one is
 * already in «Próxima quedada», CommunityHighlights), then the wall of posts. Someone outside a private community sees no wall.
 */
export default function CommunityFeed({ community, eventsSection }) {
  const { t } = useTranslation();
  const { items, loading, loadingMore, hasMore, loadMore } = eventsSection;
  const upcoming = loading ? [] : items.slice(1);
  const canSeeWall = community.visibility !== "PRIVATE" || Boolean(community.role);

  return (
    <section className="cp-feed" aria-label={t("community.feed")}>
      {upcoming.map((event) => (
        <div className="pf-item" key={event.id}>
          <EventCard event={event} origin={EVENT_ORIGINS.COMMUNITY} />
        </div>
      ))}
      {/* The wall comes after every upcoming event: while there are more, the end of the list brings them */}
      {!loading && hasMore && <LoadMore hasMore loading={loadingMore} onLoadMore={loadMore} className="pf-more" />}
      {!loading && !hasMore && canSeeWall && <CommunityWall community={community} />}
    </section>
  );
}
