import { useMemo } from "react";
import Button from "../../shared/forms/Button";
import EmptyNote from "../../shared/ui/EmptyNote";
import Skeleton from "../../shared/ui/Skeleton";
import LoadMore from "../../shared/ui/LoadMore";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import { getCommunityPastEventsRequest } from "../../features/events/services/events.service";
import PostCard from "../../features/posts/components/PostCard";
import { getCommunityPostsRequest } from "../../features/posts/services/posts.service";
import { useCursorList } from "../../features/communities/hooks/useCursorList";
import { createWallFetcher } from "../../features/communities/utils/communityWall";
import { isStaff } from "../../features/communities/utils/communityErrors";

/** The wall: posts of the captains (signed by the community, D-032) and past events, newest first (D-053.5). */
function CommunityWall({ community }) {
  const slug = community.slug || community.name;
  const fetchPage = useMemo(
    () => createWallFetcher(
      (before) => getCommunityPostsRequest(slug, before),
      (page) => getCommunityPastEventsRequest(slug, { page }),
    ),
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
        <p>{error.message || "No se ha podido cargar el muro"}</p>
        <Button variant="outline" size="small" onClick={reload}>Reintentar</Button>
      </div>
    );
  }
  return (
    <>
      {/* Empty: only the captains, who can do something about it, get a line (DESIGN §4: nothing empty for the rest) */}
      {items.length === 0 && isStaff(community.role) && (
        <EmptyNote text="Aún no hay publicaciones." actionLabel="Publica la primera" to="/posts/new" />
      )}
      {items.map((item) => (item.kind === "post" ? (
        <PostCard key={item.id} post={item.post} onDeleted={(deleted) => removeItem((it) => it.post?.id === deleted.id)} />
      ) : (
        <div className="pf-item" key={item.id}>
          <EventCard event={item.event} origin={EVENT_ORIGINS.COMMUNITY} />
        </div>
      )))}
      <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="pf-more" />
    </>
  );
}

/**
 * T65b (D-053.5): one list under the header, no tabs nor filters. First the upcoming events by date (the next one is
 * already in «Próxima quedada», CommunityHighlights), then the wall. Someone outside a private community sees no wall.
 */
export default function CommunityFeed({ community, eventsSection }) {
  const { items, loading, loadingMore, hasMore, loadMore } = eventsSection;
  const upcoming = loading ? [] : items.slice(1);
  const canSeeWall = community.visibility !== "PRIVATE" || Boolean(community.role);

  return (
    <section className="cp-feed" aria-label="Quedadas y publicaciones">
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
