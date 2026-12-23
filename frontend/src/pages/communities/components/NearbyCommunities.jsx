import { Link } from "react-router-dom";
import { communityPath } from "../../../features/communities/utils/communityPath.js";
import CommunityJoinButton from "../../../shared/components/CommunityJoinButton";
import CommunityRequestButton from "../../../shared/components/CommunityRequestButton";
import Avatar from "../../../shared/ui/Avatar";
import CommunityName from "../../../shared/ui/VerifiedBadge";
import "../Communities.css";
import "./CommunityPlace.css";
import i18n from "../../../i18n/index.js";
import { useTranslation } from "react-i18next";

const membersLabel = (count) => i18n.t("communities.members", { count });

/** D-064.3, D-081: the communities near the place she picked, the verified ones first; joining one is a tap away. */
export default function NearbyCommunities({ communities }) {
  const { t } = useTranslation();
  return (
    <section className="nearby-communities" aria-label={t("communities.nearby")}>
      <h2 className="nearby-communities__title">{t("communities.nearby")}</h2>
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
                <CommunityJoinButton communityId={community.id} role={community.role} joinLabel={t("communities.joinMe")} memberLabel={t("home.member")} />
              )}
            </div>
          </div>
        ))}
      </div>
    </section>
  );
}
