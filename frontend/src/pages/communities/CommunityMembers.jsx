import "../profile/Profile.css";
import { useMemo, useState } from "react";
import { useParams } from "react-router-dom";
import { useTranslation } from "react-i18next";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";
import EmptyNote from "../../shared/ui/EmptyNote";
import PageHeader from "../../shared/ui/PageHeader";
import ConnectionNotice from "../../shared/ui/ConnectionNotice";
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
  const { t } = useTranslation();
  const [query, setQuery] = useState("");
  const { items, loading, loadingMore, hasMore, error, offline, loadMore, retry } = useSearchSection(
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
        <EmptyNote text={t("community.membersOnly")} />
      )}
      {isMember && showSearch && (
        <div className="pf-item">
          <SearchField value={query} onChange={setQuery} onClear={() => setQuery("")} label={t("community.searchMembers")} />
        </div>
      )}
      {isMember && loading && <MemberRows />}
      {isMember && !loading && failed && offline && (
        <ConnectionNotice title={t("offline.members")} onRetry={retry} />
      )}
      {isMember && !loading && failed && !offline && (
        <div className="pf-error" role="alert">
          <p>{error}</p>
          <Button variant="outline" size="small" onClick={retry}>{t("offline.retry")}</Button>
        </div>
      )}
      {ready && items.length === 0 && <EmptyNote text={t("community.noMembers")} />}
      {ready && items.length > 0 && visible.length === 0 && (
        <p className="pf-error">{t("community.noMatch")}</p>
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
  const { t } = useTranslation();
  const { community, loading, error, offline, refetch } = useCommunityDetail(slug);

  return (
    <div className="profile-page community-members-page">
      <PageHeader title={t("community.membersTitle")} onBack={goBack} />
      {loading && <MemberRows />}
      {!loading && offline && <ConnectionNotice title={t("offline.members")} onRetry={refetch} />}
      {!loading && !offline && (error || !community) && <FormError message={error || t("community.notFound")} />}
      {!loading && community && <CommunityMembersList community={community} />}
    </div>
  );
}
