import "./Profile.css";
import { useParams } from "react-router-dom";
import { useSearchSection } from "../../features/search/hooks/useSearchSection";
import { getMyCommunitiesRequest, getUserCommunitiesRequest } from "../../features/communities/services/communities.service";
import CommunityRow from "../../features/search/components/CommunityRow";
import PageHeader from "../../shared/ui/PageHeader";
import EmptyNote from "../../shared/ui/EmptyNote";
import LoadMore from "../../shared/ui/LoadMore";
import useBack from "../../shared/hooks/useBack";
import { ErrorBox, Rows } from "./ProfileSections";
import { useTranslation } from "react-i18next";

/**
 * «Ver todas» of the «Comunidades» section (D-079, T97): all of hers (/me/communities) or someone else's public ones
 * (/users/:username/communities), as rows with the join button.
 */
function ProfileCommunitiesPage() {
  const { t } = useTranslation();
  const { username } = useParams();
  const isOwn = !username;
  const goBack = useBack(isOwn ? "/me" : `/users/${username}`);

  const { items, loading, loadingMore, hasMore, error, loadMore, retry } = useSearchSection(
    (page) => (isOwn ? getMyCommunitiesRequest({ page }) : getUserCommunitiesRequest(username, { page })),
    isOwn ? "communities:me" : `communities:${username}`,
  );
  // A failed next page keeps what is loaded, and LoadMore to retry only that page (BUG-223)
  const failed = Boolean(error) && items.length === 0;

  return (
    <div className="profile-page">
      <PageHeader title={t("nav.communities")} onBack={goBack} />
      <div className="pf-panel" aria-busy={loading || undefined}>
        {loading && <Rows count={3} height="64px" />}
        {!loading && failed && <ErrorBox message={error} onRetry={retry} />}
        {!loading && !failed && items.length === 0 && (
          isOwn
            ? <EmptyNote text={t("communities.none")} actionLabel={t("profile.joinOne")} to="/communities" />
            : <EmptyNote text={t("profile.noPublicCommunities")} />
        )}
        {!loading && !failed && items.map((community) => <CommunityRow key={community.id} community={community} />)}
        {!loading && !failed && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="pf-more" />}
      </div>
    </div>
  );
}

export default ProfileCommunitiesPage;
