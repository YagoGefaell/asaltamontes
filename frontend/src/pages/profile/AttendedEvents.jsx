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

/**
 * T90 (D-072): the events she went to (confirmed attendance), the most recent first. Her own (/me/attended) or a
 * friend's (/users/:username/attended); the server refuses anyone else. Nothing links here yet: the scrollable
 * profile will (D-079, T97).
 */
function AttendedEvents() {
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

  return (
    <div className="profile-page">
      <PageHeader title={isOwn ? "Quedadas a las que fuiste" : "Quedadas a las que fue"} onBack={goBack} />
      <div className="pf-panel" aria-busy={loading || undefined}>
        {loading && (
          <div className="pf-skeletons" data-testid="attended-skeleton">
            <Skeleton height="104px" />
            <Skeleton height="104px" />
          </div>
        )}
        {!loading && error && (
          <div className="pf-error" role="alert">
            <p>{error}</p>
            <Button variant="outline" size="small" onClick={retry}>Reintentar</Button>
          </div>
        )}
        {!loading && !error && items.length === 0 && (
          isOwn
            ? <EmptyNote text="Aún no has ido a ninguna quedada." actionLabel="Busca una" to="/events" />
            : <EmptyNote text="Aún no ha ido a ninguna quedada." />
        )}
        {!loading && !error && items.map((event) => (
          <div className="pf-item" key={event.id}>
            <EventCard event={event} />
          </div>
        ))}
        {!loading && !error && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} className="pf-more" />}
      </div>
    </div>
  );
}

export default AttendedEvents;
