import { FaMapMarkerAlt } from "react-icons/fa";
import { MdVerified } from "react-icons/md";
import Button from "../../shared/forms/Button";
import Skeleton from "../../shared/ui/Skeleton";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import CommunityPastEvents from "./CommunityPastEvents";
import "../../shared/ui/VerifiedBadge.css";

/**
 * T65a (C-1, V-4): what the page says at a glance, in this order: the next event (with «Voy»), the city, the seal and
 * the events it already held. Without a next event there is no block at all (Yago, PR 456). The captains are in the
 * header (CommunityCaptains). The zone (T82) will take the place of the city.
 */
export default function CommunityHighlights({ community, eventsSection }) {
  const { items, loading, error, retry } = eventsSection;
  const next = items[0];
  const location = [community.city, community.province].filter(Boolean).join(", ");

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

      {(location || community.verified) && (
        <ul className="cp-facts" aria-label="Sobre la comunidad">
          {location && (
            <li className="cp-fact">
              <FaMapMarkerAlt aria-hidden="true" className="cp-fact__icon" />
              <span>{location}</span>
            </li>
          )}
          {community.verified && (
            <li className="cp-fact">
              <MdVerified aria-hidden="true" className="cp-fact__icon verified-badge" />
              <span>Verificada por Asaltamontes</span>
            </li>
          )}
        </ul>
      )}

      <CommunityPastEvents community={community} />
    </>
  );
}
