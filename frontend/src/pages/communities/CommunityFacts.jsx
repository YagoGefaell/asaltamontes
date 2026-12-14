import { FaMapMarkerAlt } from "react-icons/fa";
import { MdVerified } from "react-icons/md";
import "../../shared/ui/VerifiedBadge.css";

/**
 * The city and the seal, right under the name so they are seen at once (Yago, PR 456). The zone (T82) will take the
 * place of the city. Without either, nothing.
 */
export default function CommunityFacts({ community }) {
  const location = [community.city, community.province].filter(Boolean).join(", ");
  if (!location && !community.verified) return null;

  return (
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
  );
}
