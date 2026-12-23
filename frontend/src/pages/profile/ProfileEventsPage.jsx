import "./Profile.css";
import { useEffect, useMemo, useState } from "react";
import { useParams } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import { useSearchSection } from "../../features/search/hooks/useSearchSection";
import { getMyDraftsRequest, getUserEventsRequest } from "../../features/events/services/events.service";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import PageHeader from "../../shared/ui/PageHeader";
import EmptyNote from "../../shared/ui/EmptyNote";
import LoadMore from "../../shared/ui/LoadMore";
import useBack from "../../shared/hooks/useBack";
import { ErrorBox, Rows } from "./ProfileSections";
import { useTranslation } from "react-i18next";

/** Her drafts (T57c), first on her own list: only she sees them. A failure just leaves them out. */
function OwnDrafts() {
  const { t } = useTranslation();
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
    <section className="pf-drafts" aria-label={t("profile.draftsTitle")}>
      {drafts.map((event) => (
        <div className="pf-item" key={event.id}>
          <EventCard event={event} draft />
        </div>
      ))}
    </section>
  );
}

/**
 * «Ver todas» of the «Quedadas» section (D-079, T97): the upcoming events she organizes and the viewer can see (D-023),
 * hers (/me/events, with her drafts first) or someone else's (/users/:username/events).
 */
function ProfileEventsPage() {
  const { t } = useTranslation();
  const { username: param } = useParams();
  const { currentUser } = useAuth();
  const { userProfile } = useUserProfile() ?? {};
  const isOwn = !param;
  const username = param ?? currentUser?.username ?? userProfile?.username ?? null;
  const goBack = useBack(isOwn ? "/me" : `/users/${param}`);
  const from = useMemo(() => new Date().toISOString(), []);

  const { items, loading, loadingMore, hasMore, error, loadMore, retry } = useSearchSection(
    (page) => getUserEventsRequest(username, { page, from }),
    `organized:${username}`,
    Boolean(username),
  );
  // A failed next page keeps what is loaded, and LoadMore to retry only that page (BUG-223)
  const failed = Boolean(error) && items.length === 0;

  return (
    <div className="profile-page">
      <PageHeader title={isOwn ? t("profile.organizedOwn") : t("profile.organized")} onBack={goBack} />
      <div className="pf-panel" aria-busy={loading || undefined}>
        {isOwn && <OwnDrafts />}
        {loading && <Rows height="104px" />}
        {!loading && failed && <ErrorBox message={error} onRetry={retry} />}
        {!loading && !failed && items.length === 0 && (
          isOwn
            ? <EmptyNote text={t("profile.noOrganizedOwn")} actionLabel={t("profile.organizeOne")} to="/events/new" />
            : <EmptyNote text={t("profile.noOrganized")} />
        )}
        {!loading && !failed && items.map((event) => (
          <div className="pf-item" key={event.id}>
            <EventCard event={event} origin={EVENT_ORIGINS.PROFILE} />
          </div>
        ))}
        {!loading && !failed && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="pf-more" />}
      </div>
    </div>
  );
}

export default ProfileEventsPage;
