import { Link } from "react-router-dom";
import { communityPath } from "../../../features/communities/utils/communityPath.js";
import CommunityJoinButton from "../../../shared/components/CommunityJoinButton";
import CommunityRequestButton from "../../../shared/components/CommunityRequestButton";
import Button from "../../../shared/forms/Button.jsx";
import Avatar from "../../../shared/ui/Avatar";
import CommunityName from "../../../shared/ui/VerifiedBadge";
import "../Communities.css";
import "./ZonePicker.css";

const membersLabel = (count) => `${count} ${count === 1 ? "miembro" : "miembros"}`;

/** «Ya existe Asaltamontes Vigo (oficial). ¿Quieres unirte?» or, with several, the question for all of them. */
function zoneCommunitiesTitle(communities) {
  if (communities.length === 1) {
    const [only] = communities;
    return `Ya existe ${only.name}${only.verified ? " (oficial)" : ""}. ¿Quieres unirte?`;
  }
  return "Ya hay comunidades en esta zona. ¿Quieres unirte a una?";
}

/** D-064.3: the communities already in the zone she picked, before creating another one. */
export default function ZoneCommunities({ communities, onCreateAnyway }) {
  return (
    <section className="zone-communities" aria-label="Comunidades de la zona">
      <h2 className="zone-communities__title">{zoneCommunitiesTitle(communities)}</h2>
      <div className="communities-list">
        {communities.map((community) => (
          <div key={community.id} className="community-row">
            <Link to={communityPath(community)} className="community-row__link">
              <Avatar src={community.imageUrl} name={community.name} size="lg" />
              <span className="community-row__text">
                <CommunityName name={community.name} verified={community.verified} className="community-row__name" />
                <span className="community-members">
                  {[community.city, membersLabel(community.memberCount)].filter(Boolean).join(" · ")}
                </span>
              </span>
            </Link>
            <div className="community-row__action">
              {community.visibility === "PRIVATE" && !community.role ? (
                <CommunityRequestButton communityId={community.id} joinRequested={Boolean(community.joinRequested)} />
              ) : (
                <CommunityJoinButton communityId={community.id} role={community.role} joinLabel="Unirme" memberLabel="Miembro" />
              )}
            </div>
          </div>
        ))}
      </div>
      <Button variant="secondary" onClick={onCreateAnyway}>Crear otra igualmente</Button>
    </section>
  );
}
