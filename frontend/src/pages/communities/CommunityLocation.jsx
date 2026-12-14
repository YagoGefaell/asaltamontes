import { FaMapMarkerAlt } from "react-icons/fa";

/**
 * The city of the community, in grey with its icon, under the description (Yago, PR 456). The zone (T82) will take its
 * place. Without a city, nothing. The seal is only the icon next to the name.
 */
export default function CommunityLocation({ community }) {
  const location = [community.city, community.province].filter(Boolean).join(", ");
  if (!location) return null;

  return (
    <p className="cp-location">
      <FaMapMarkerAlt aria-hidden="true" className="cp-location__icon" />
      <span>{location}</span>
    </p>
  );
}
