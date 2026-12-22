import "../profile/Profile.css";
import { useMemo, useState } from "react";
import { useParams } from "react-router-dom";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";
import EmptyNote from "../../shared/ui/EmptyNote";
import PageHeader from "../../shared/ui/PageHeader";
import SearchField from "../../shared/ui/SearchField";
import Skeleton from "../../shared/ui/Skeleton";
import UserCard from "../../shared/ui/UserCard";
import LoadMore from "../../shared/ui/LoadMore";
import { useSearchSection } from "../../features/search/hooks/useSearchSection";
import { getCommunityMembersPageRequest } from "../../features/communities/services/communities.service";
import { useCommunityDetail } from "../../features/communities/hooks/useCommunityDetail";
import { communityPath } from "../../features/communities/utils/communityPath";
import useBack from "../../shared/hooks/useBack";

// Above this many members the list gets a search field
export const MEMBERS_SEARCH_THRESHOLD = 20;

function MemberRows() {
  return (
    <div className="pf-skeletons" data-testid="community-skeleton">
      {[0, 1, 2].map((i) => <Skeleton key={i} height="56px" />)}
    </div>
  );
}

/** Members of a community in UserCard rows, paged; only members get the list (BUG-066). */
export function CommunityMembersList({ community }) {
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
  // A failed next page keeps what is loaded, and LoadMore to retry only that page (BUG-223)
  const failed = Boolean(error) && items.length === 0;
  const ready = isMember && !loading && !failed;

  return (
    <div className="pf-panel" aria-busy={loading || undefined}>
      {!isMember && (
        <EmptyNote text="Solo las miembros ven la lista." />
      )}
      {isMember && showSearch && (
        <div className="pf-item">
          <SearchField value={query} onChange={setQuery} onClear={() => setQuery("")} label="Buscar miembros" />
        </div>
      )}
      {isMember && loading && <MemberRows />}
      {isMember && !loading && failed && (
        <div className="pf-error" role="alert">
          <p>{error}</p>
          <Button variant="outline" size="small" onClick={retry}>Reintentar</Button>
        </div>
      )}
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

/** T65b (D-053.5): the members open from «N miembros» in the header of the community, on their own screen. */
export default function CommunityMembers() {
  const { slug } = useParams();
  const goBack = useBack(communityPath({ slug }));
  const { community, loading, error } = useCommunityDetail(slug);

  return (
    <div className="profile-page community-members-page">
      <PageHeader title="Miembros" onBack={goBack} />
      {loading && <MemberRows />}
      {!loading && (error || !community) && <FormError message={error || "Comunidad no encontrada"} />}
      {!loading && community && <CommunityMembersList community={community} />}
    </div>
  );
}
