import { useCallback, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import Button from "../../shared/forms/Button";
import EmptyNote from "../../shared/ui/EmptyNote";
import SearchField from "../../shared/ui/SearchField";
import Skeleton from "../../shared/ui/Skeleton";
import PostsTab from "../../features/posts/components/PostsTab";
import { getCommunityPostsRequest } from "../../features/posts/services/posts.service";
import UserCard from "../../shared/ui/UserCard";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import { useSearchSection } from "../../features/search/hooks/useSearchSection";
import { getCommunityMembersPageRequest } from "../../features/communities/services/communities.service";
import { isStaff } from "../../features/communities/utils/communityErrors";
import LoadMore from "../../shared/ui/LoadMore";

// Above this many members the list gets a search field
export const MEMBERS_SEARCH_THRESHOLD = 20;

function Rows({ count = 2, height }) {
  return (
    <div className="pf-skeletons" data-testid="community-skeleton">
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

/** "Publicaciones" tab (T22b), first of the community. Owner and moderators publish from the create screen (D-025). */
export function CommunityPostsTab({ community }) {
  const slug = community.slug || community.name;
  const fetchPage = useCallback((before) => getCommunityPostsRequest(slug, before), [slug]);
  return (
    <PostsTab
      panelId="community-panel-posts"
      tabId="community-posts"
      fetchPage={fetchPage}
      emptyText="Aún no hay publicaciones."
      emptyActionLabel={isStaff(community.role) ? "Publica la primera" : undefined}
      emptyTo="/posts/new"
    />
  );
}

/** "Quedadas" tab: upcoming events of the community (the page loads the list, which also feeds its counter). */
export function CommunityEventsTab({ community, section }) {
  const navigate = useNavigate();
  const { items, loading, loadingMore, hasMore, error, loadMore, retry } = section;
  const canCreate = isStaff(community.role);
  const createButton = (
    <Button size="small" onClick={() => navigate(`/events/new?community=${community.id}`)}>Crear quedada</Button>
  );

  return (
    <div className="pf-panel" role="tabpanel" id="community-panel-events" aria-labelledby="community-events" aria-busy={loading || undefined}>
      {canCreate && items.length > 0 && (
        <div className="pf-item">{createButton}</div>
      )}
      {loading && <Rows height="104px" />}
      {!loading && error && <ErrorBox message={error} onRetry={retry} />}
      {/* T86b: any member can organize one in her community (the form only offers the ones she can) */}
      {!loading && !error && items.length === 0 && (
        <EmptyNote
          text="Aún no hay quedadas."
          actionLabel={community.role ? "Sé la primera en organizar una" : undefined}
          to={`/events/new?community=${community.id}`}
        />
      )}
      {!loading && !error && items.map((event) => (
        <div className="pf-item" key={event.id}>
          <EventCard event={event} origin={EVENT_ORIGINS.COMMUNITY} />
        </div>
      ))}
      {!loading && !error && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="pf-more" />}
    </div>
  );
}

/** "Miembros" tab: UserCard rows, paged; only members get the list (BUG-066). */
export function CommunityMembersTab({ community }) {
  const isMember = Boolean(community.role);
  const [query, setQuery] = useState("");
  const { items, loading, loadingMore, hasMore, error, loadMore, retry } = useSearchSection(
    (page) => getCommunityMembersPageRequest(community.id, page),
    `community-members:${community.id}`,
    isMember,
  );

  const needle = query.trim().toLowerCase().replace(/^@/, "");
  const visible = useMemo(
    () => (needle
      ? items.filter((m) => m.username.toLowerCase().includes(needle) || (m.fullName || "").toLowerCase().includes(needle))
      : items),
    [items, needle],
  );
  const showSearch = community.memberCount > MEMBERS_SEARCH_THRESHOLD;
  const ready = isMember && !loading && !error;

  return (
    <div className="pf-panel" role="tabpanel" id="community-panel-members" aria-labelledby="community-members" aria-busy={loading || undefined}>
      {!isMember && (
        <EmptyNote text="Solo las miembros ven la lista." />
      )}
      {isMember && showSearch && (
        <div className="pf-item">
          <SearchField value={query} onChange={setQuery} onClear={() => setQuery("")} label="Buscar miembros" />
        </div>
      )}
      {isMember && loading && <Rows count={3} height="56px" />}
      {isMember && !loading && error && <ErrorBox message={error} onRetry={retry} />}
      {ready && items.length === 0 && <EmptyNote text="Aún no hay más miembros." />}
      {ready && items.length > 0 && visible.length === 0 && (
        <p className="pf-error">Ninguna miembro coincide con la búsqueda.</p>
      )}
      {ready && visible.map((member) => (
        <UserCard
          key={member.username}
          fullName={member.fullName}
          username={member.username}
          profilePictureUrl={member.profilePictureUrl}
        />
      ))}
      {ready && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="pf-more" />}
    </div>
  );
}
