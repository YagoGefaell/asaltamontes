import { useEffect } from "react";
import { useNavigate, useParams } from "react-router-dom";
import Loading from "../../../shared/components/Loading";
import FormError from "../../../shared/forms/FormError";
import { useCommunityDetail } from "../../../features/communities/hooks/useCommunityDetail";
import { communityPath } from "../../../features/communities/utils/communityPath";
import { isStaff } from "../../../features/communities/utils/communityErrors";
import CommunityEditForm from "./CommunityEditForm";
import CommunityFigures from "./CommunityFigures";
import CommunityVerification from "./CommunityVerification";
import MemberAdminList from "./MemberAdminList";
import ModerationLog from "./ModerationLog";
import { BannedList, JoinRequestList } from "./PersonRequestList";
import "./CommunityModeration.css";
import { useTranslation } from "react-i18next";

const SECTIONS = {
  // The title of each one is communitySettings.sections.<section>
  edit: {},
  members: {},
  requests: { privateOnly: true },
  banned: {},
  log: {},
  verification: { ownerOnly: true },
  figures: { verifiedOnly: true },
};

/** One screen of the moderation area: /communities/:slug/settings/:section (owner and moderators). */
export default function CommunitySettingsSection() {
  const { t } = useTranslation();
  const { slug, section } = useParams();
  const navigate = useNavigate();
  const { community, setCommunity, loading, error, refetch } = useCommunityDetail(slug);
  const definition = SECTIONS[section];

  const allowed = community && isStaff(community.role);
  useEffect(() => {
    if (!loading && community && !allowed) navigate(communityPath(community), { replace: true });
  }, [loading, community, allowed, navigate]);

  if (loading) return <Loading />;
  if (error || !community) return <FormError message={error || t("community.notFound")} />;
  if (!allowed) return null;

  const settingsPath = communityPath(community, "/settings");
  if (!definition || (definition.privateOnly && community.visibility !== "PRIVATE") || (definition.ownerOnly && community.role !== "OWNER")
    || (definition.verifiedOnly && !community.verified)) {
    return <FormError message={t("communitySettings.noSection")} />;
  }

  return (
    <div className="community-settings-section">
      <h2 className="moderation-section-title">{t(`communitySettings.sections.${section}`)}</h2>
      {section === "edit" && (
        <CommunityEditForm
          community={community}
          onSaved={(updated) => {
            setCommunity((prev) => ({ ...prev, ...updated }));
            navigate(settingsPath);
          }}
        />
      )}
      {section === "members" && <MemberAdminList community={community} onOwnershipTransferred={refetch} />}
      {section === "requests" && <JoinRequestList community={community} />}
      {section === "banned" && <BannedList community={community} />}
      {section === "log" && <ModerationLog community={community} />}
      {section === "verification" && <CommunityVerification community={community} />}
      {section === "figures" && <CommunityFigures community={community} />}
    </div>
  );
}
