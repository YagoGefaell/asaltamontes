import Button from "../../shared/forms/Button";
import Skeleton from "../../shared/ui/Skeleton";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import CommunityPastEvents from "./CommunityPastEvents";

/**
 * T65a (C-1, V-4): what the page says at a glance below the header: the next event (with «Voy») and then the last
 * events it held. Without a next event there is no block at all (Yago, PR 456). The captains, the city and the seal
 * are in the header (CommunityCaptains, CommunityFacts).
 */
export default function CommunityHighlights({ community, eventsSection }) {
  const { items, loading, error, retry } = eventsSection;
  const next = items[0];

  return (
    <>
      {(loading || error || next) && (
        <section className="cp-next" aria-label="Próxima quedada">
          <h2 className="cp-heading">Próxima quedada</h2>
          {loading && <Skeleton height="104px" />}
          {!loading && error && (
            <div className="pf-error" role="alert">
              <p>{error}</p>
              <Button variant="outline" size="small" onClick={retry}>Reintentar</Button>
            </div>
          )}
          {!loading && !error && <EventCard event={next} origin={EVENT_ORIGINS.COMMUNITY} />}
        </section>
      )}

      <CommunityPastEvents community={community} />
    </>
  );
}
