import { Link } from "react-router-dom";
import { FaMapMarkerAlt } from "react-icons/fa";
import { FiCalendar } from "react-icons/fi";
import { MdVerified } from "react-icons/md";
import Button from "../../shared/forms/Button";
import EmptyNote from "../../shared/ui/EmptyNote";
import Skeleton from "../../shared/ui/Skeleton";
import Avatar from "../../shared/ui/Avatar";
import EventCard from "../../features/events/components/EventCard";
import { EVENT_ORIGINS } from "../../features/events/utils/eventOrigins.js";
import "../../shared/ui/VerifiedBadge.css";

const firstName = (person) => (person.fullName || person.username).trim().split(/\s+/)[0];

/**
 * T65a (C-1, V-4): what the page says at a glance, in this order: the next event (with «Voy»), the city, the captains,
 * the seal and how many events it held in the last 30 days. The zone (T82) will take the place of the city.
 */
export default function CommunityHighlights({ community, eventsSection }) {
  const { items, loading, error, retry } = eventsSection;
  const next = items[0];
  const location = [community.city, community.province].filter(Boolean).join(", ");
  const captains = community.captains ?? [];
  const recent = community.eventsLast30Days ?? 0;

  return (
    <>
      <section className="cp-next" aria-label="Próxima quedada">
        <h2 className="cp-heading">Próxima quedada</h2>
        {loading && <Skeleton height="104px" />}
        {!loading && error && (
          <div className="pf-error" role="alert">
            <p>{error}</p>
            <Button variant="outline" size="small" onClick={retry}>Reintentar</Button>
          </div>
        )}
        {!loading && !error && next && <EventCard event={next} origin={EVENT_ORIGINS.COMMUNITY} />}
        {!loading && !error && !next && (
          <EmptyNote
            text="No hay ninguna a la vista."
            actionLabel={community.role ? "¿Organizas la próxima?" : undefined}
            to={`/events/new?community=${community.id}`}
          />
        )}
      </section>

      {(location || captains.length > 0 || community.verified || recent > 0) && (
        <ul className="cp-facts" aria-label="Sobre la comunidad">
          {location && (
            <li className="cp-fact">
              <FaMapMarkerAlt aria-hidden="true" className="cp-fact__icon" />
              <span>{location}</span>
            </li>
          )}
          {captains.length > 0 && (
            <li className="cp-fact cp-fact--captains">
              <span className="cp-fact__label">Capitanas</span>
              <span className="cp-captains">
                {captains.map((captain) => (
                  <Link key={captain.username} to={`/users/${captain.username}`} className="cp-captain">
                    <Avatar src={captain.profilePictureUrl} name={captain.fullName || captain.username} size={28} />
                    <span>{firstName(captain)}</span>
                  </Link>
                ))}
              </span>
            </li>
          )}
          {community.verified && (
            <li className="cp-fact">
              <MdVerified aria-hidden="true" className="cp-fact__icon verified-badge" />
              <span>Verificada por Asaltamontes</span>
            </li>
          )}
          {recent > 0 && (
            <li className="cp-fact">
              <FiCalendar aria-hidden="true" className="cp-fact__icon" />
              <span>{recent === 1 ? "1 quedada" : `${recent} quedadas`} en los últimos 30 días</span>
            </li>
          )}
        </ul>
      )}
    </>
  );
}
