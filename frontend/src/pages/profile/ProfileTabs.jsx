import { useCallback, useEffect, useMemo, useState } from "react";
import EmptyNote from "../../shared/ui/EmptyNote";
import Skeleton from "../../shared/ui/Skeleton";
import Button from "../../shared/forms/Button";
import PostsTab from "../../features/posts/components/PostsTab";
import { getUserPostsRequest } from "../../features/posts/services/posts.service";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import CommunityRow from "../../features/search/components/CommunityRow";
import { useEvents } from "../../features/events/hooks/useEvents";
import { useSearchSection } from "../../features/search/hooks/useSearchSection";
import { getMyDraftsRequest, getUserEventsRequest } from "../../features/events/services/events.service";
import { getMyCommunitiesRequest, getUserCommunitiesRequest } from "../../features/communities/services/communities.service";
import LoadMore from "../../shared/ui/LoadMore";

function Rows({ count = 2, height }) {
  return (
    <div className="pf-skeletons" data-testid="profile-skeleton">
      {Array.from({ length: count }, (_, i) => (
        <Skeleton key={i} height={height} />
      ))}
    </div>
  );
}

function ErrorBox({ message, onRetry }) {
  return (
    <div className="pf-error" role="alert">
      <p>{message}</p>
      <Button variant="outline" size="small" onClick={onRetry}>Reintentar</Button>
    </div>
  );
}

/** "Publicaciones" tab (T22b), first of the profile: hers or another user's, as a list of full publications. */
export function ProfilePosts({ username, isOwn = false }) {
  const fetchPage = useCallback((before) => getUserPostsRequest(username, before), [username]);
  return (
    <PostsTab
      panelId="profile-panel-posts"
      tabId="profile-posts"
      fetchPage={fetchPage}
      emptyText={isOwn ? "Aún no has publicado nada." : "Aún no hay publicaciones."}
      emptyActionLabel={isOwn ? "Publica algo" : undefined}
      emptyTo="/posts/new"
    />
  );
}

/** Her drafts (T57c), first in her own «Quedadas»: only she sees them. A failure just leaves them out. */
function OwnDrafts() {
  const [drafts, setDrafts] = useState([]);
  useEffect(() => {
    let active = true;
    getMyDraftsRequest({ size: 20 })
      .then((result) => active && setDrafts(result.items))
      .catch(() => {});
    return () => {
      active = false;
    };
  }, []);
  if (drafts.length === 0) return null;
  return (
    <section className="pf-drafts" aria-label="Borradores">
      {drafts.map((event) => (
        <div className="pf-item" key={event.id}>
          <EventCard event={event} draft />
        </div>
      ))}
    </section>
  );
}

/** "Quedadas" tab of her own profile: her drafts, then the upcoming events she is going to or organizes. */
export function ProfileEvents({ username = null }) {
  const filters = useMemo(() => ({ from: new Date().toISOString(), mine: true }), []);
  const ownEvents = useEvents(filters, !username);
  // Another user's profile: what she organizes and I can see (never her attendance, D-023)
  const theirs = useSearchSection(
    (page) => getUserEventsRequest(username, { page, from: new Date().toISOString() }),
    `events:${username}`,
    Boolean(username),
  );
  const { events, setEvents, loading, loadingMore, hasMore, loadMore, error, refetch } = username
    ? { events: theirs.items, setEvents: () => {}, loading: theirs.loading, loadingMore: theirs.loadingMore,
        hasMore: theirs.hasMore, loadMore: theirs.loadMore, error: theirs.error, refetch: theirs.retry }
    : ownEvents;
  const replace = (updated) =>
    setEvents((prev) => prev.map((e) => (e.id === updated.id ? { ...e, ...updated } : e)));

  return (
    <div className="pf-panel" role="tabpanel" id="profile-panel-events" aria-labelledby="profile-events" aria-busy={loading || undefined}>
      {!username && <OwnDrafts />}
      {loading && <Rows height="104px" />}
      {!loading && error && <ErrorBox message={error} onRetry={refetch} />}
      {!loading && !error && events.length === 0 && (
        username
          ? <EmptyNote text="No hay quedadas a la vista." />
          : <EmptyNote text="Aún no tienes quedadas." actionLabel="Busca una" to="/events" />
      )}
      {!loading && !error && events.map((event) => (
        <div className="pf-item" key={event.id}>
          <EventCard event={event} onChange={replace} origin={EVENT_ORIGINS.PROFILE} />
        </div>
      ))}
      {!loading && !error && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="pf-more" />}
    </div>
  );
}

/** "Comunidades" tab of her own profile. */
export function ProfileCommunities({ username = null }) {
  const { items, loading, loadingMore, hasMore, error, loadMore, retry } = useSearchSection(
    (page) => (username ? getUserCommunitiesRequest(username, { page }) : getMyCommunitiesRequest({ page })),
    username ? `communities:${username}` : "mine",
  );

  return (
    <div className="pf-panel" role="tabpanel" id="profile-panel-communities" aria-labelledby="profile-communities" aria-busy={loading || undefined}>
      {loading && <Rows count={3} height="64px" />}
      {!loading && error && <ErrorBox message={error} onRetry={retry} />}
      {!loading && !error && items.length === 0 && (
        username
          ? <EmptyNote text="Sin comunidades públicas." />
          : <EmptyNote text="Aún no estás en ninguna comunidad." actionLabel="Únete a una" to="/communities" />
      )}
      {!loading && !error && items.map((community) => <CommunityRow key={community.id} community={community} />)}
      {!loading && !error && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="pf-more" />}
    </div>
  );
}
