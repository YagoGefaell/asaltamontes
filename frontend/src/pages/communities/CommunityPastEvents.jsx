import Button from "../../shared/forms/Button";
import LoadMore from "../../shared/ui/LoadMore";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import { getCommunityPastEventsRequest } from "../../features/events/services/events.service";
import { useSearchSection } from "../../features/search/hooks/useSearchSection";
import "../../features/events/components/UpcomingNearStrip.css";

/**
 * «Últimas quedadas» (Yago, PR 456): the events the community already held, the most recent first, in a strip of compact
 * cards that scrolls sideways and brings more pages at its end. Nothing while loading or when there are none; someone
 * outside a private community does not get it, as with the wall.
 */
export default function CommunityPastEvents({ community }) {
  const slug = community.slug || community.name;
  const canSee = community.visibility !== "PRIVATE" || Boolean(community.role);
  const { items, loading, loadingMore, error, hasMore, loadMore, retry } = useSearchSection(
    (page) => getCommunityPastEventsRequest(slug, { page }),
    `community-past-events:${community.id}`,
    canSee,
  );

  if (!canSee || loading) return null;
  if (error && items.length === 0) {
    return (
      <div className="pf-error" role="alert">
        <p>{error}</p>
        <Button variant="outline" size="small" onClick={retry}>Reintentar</Button>
      </div>
    );
  }
  if (items.length === 0) return null;
  // Yago, PR 456: a lone event takes the whole width instead of staying to one side; with more, the sideways strip
  const single = items.length === 1 && !hasMore;

  return (
    <section className="cp-past" aria-labelledby="cp-past-title">
      <h2 id="cp-past-title" className="cp-heading cp-past__title">Últimas quedadas</h2>
      <ul className={`upcoming-strip${single ? " cp-past__strip--single" : ""}`}>
        {items.map((event) => (
          <li key={event.id} className="upcoming-strip__item">
            <EventCard event={event} variant="compact" origin={EVENT_ORIGINS.COMMUNITY} />
          </li>
        ))}
        {hasMore && (
          <li className="upcoming-strip__item cp-past__more">
            <LoadMore hasMore loading={loadingMore} onLoadMore={loadMore} label="Ver más" />
          </li>
        )}
      </ul>
    </section>
  );
}
