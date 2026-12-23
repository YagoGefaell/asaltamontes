import Button from "../../shared/forms/Button";
import LoadMore from "../../shared/ui/LoadMore";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import "../../features/events/components/UpcomingNearStrip.css";
import { useTranslation } from "react-i18next";

/**
 * «Últimas quedadas» (Yago, PR 456): a strip of compact cards that scrolls sideways and brings more pages at its end.
 * Nothing while loading or when there are none. Its list comes from useCommunityPastEvents.
 */
export default function CommunityPastEvents({ section }) {
  const { t } = useTranslation();
  const { canSee, items, loading, loadingMore, error, hasMore, loadMore, retry } = section;

  if (!canSee || loading) return null;
  if (error && items.length === 0) {
    return (
      <div className="pf-error" role="alert">
        <p>{error}</p>
        <Button variant="outline" size="small" onClick={retry}>{t("offline.retry")}</Button>
      </div>
    );
  }
  if (items.length === 0) return null;
  // Yago, PR 456: a lone event takes the whole width instead of staying to one side; with more, the sideways strip
  const single = items.length === 1 && !hasMore;

  return (
    <section className="cp-past" aria-labelledby="cp-past-title">
      <h2 id="cp-past-title" className="cp-heading cp-past__title">{t("community.pastEvents")}</h2>
      <ul className={`upcoming-strip${single ? " cp-past__strip--single" : ""}`}>
        {items.map((event) => (
          <li key={event.id} className="upcoming-strip__item">
            <EventCard event={event} variant="compact" origin={EVENT_ORIGINS.COMMUNITY} />
          </li>
        ))}
        {hasMore && (
          <li className="upcoming-strip__item cp-past__more">
            <LoadMore hasMore loading={loadingMore} onLoadMore={loadMore} label={t("community.seeMore")} />
          </li>
        )}
      </ul>
    </section>
  );
}
