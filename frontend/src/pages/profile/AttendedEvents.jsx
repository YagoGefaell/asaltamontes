import "./Profile.css";
import { useParams } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import { useSearchSection } from "../../features/search/hooks/useSearchSection";
import { getUserAttendedEventsRequest } from "../../features/events/services/events.service";
import EventCard from "../../features/events/components/EventCard";
import PageHeader from "../../shared/ui/PageHeader";
import EmptyNote from "../../shared/ui/EmptyNote";
import Skeleton from "../../shared/ui/Skeleton";
import LoadMore from "../../shared/ui/LoadMore";
import Button from "../../shared/forms/Button";
import useBack from "../../shared/hooks/useBack";
import { useTranslation } from "react-i18next";

/**
 * T90 (D-072): the events she went to (confirmed attendance), the most recent first. Her own (/me/attended) or a
 * friend's (/users/:username/attended); the server refuses anyone else. Opened from the «Quedadas» section of the
 * profile (D-079, T97).
 */
function AttendedEvents() {
  const { t } = useTranslation();
  const { username: param } = useParams();
  const { currentUser } = useAuth();
  const { userProfile } = useUserProfile() ?? {};
  const isOwn = !param;
  const username = param ?? currentUser?.username ?? userProfile?.username ?? null;
  const goBack = useBack(isOwn ? "/me" : `/users/${param}`);

  const { items, loading, loadingMore, hasMore, error, loadMore, retry } = useSearchSection(
    (page) => getUserAttendedEventsRequest(username, { page }),
    `attended:${username}`,
    Boolean(username),
  );
  // A failed next page keeps what is loaded, and LoadMore to retry only that page (BUG-223)
  const failed = Boolean(error) && items.length === 0;

  return (
    <div className="profile-page">
      <PageHeader title={isOwn ? t("profile.attendedTitleOwn") : t("profile.attendedTitle")} onBack={goBack} />
      <div className="pf-panel" aria-busy={loading || undefined}>
        {loading && (
          <div className="pf-skeletons" data-testid="attended-skeleton">
            <Skeleton height="104px" />
            <Skeleton height="104px" />
          </div>
        )}
        {!loading && failed && (
          <div className="pf-error" role="alert">
            <p>{error}</p>
            <Button variant="outline" size="small" onClick={retry}>{t("offline.retry")}</Button>
          </div>
        )}
        {!loading && !failed && items.length === 0 && (
          isOwn
            ? <EmptyNote text={t("profile.noAttendedOwn")} actionLabel={t("profile.findOne")} to="/events" />
            : <EmptyNote text={t("profile.noAttended")} />
        )}
        {!loading && !failed && items.map((event) => (
          <div className="pf-item" key={event.id}>
            <EventCard event={event} />
          </div>
        ))}
        {!loading && !failed && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="pf-more" />}
      </div>
    </div>
  );
}

export default AttendedEvents;
