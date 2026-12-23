import "../profile/Profile.css";
import "./CommunityProfileDetail.css";
import { useEffect } from "react";
import { useParams, useNavigate } from "react-router-dom";
import { FiSettings } from "react-icons/fi";
import { useTranslation } from "react-i18next";
import CommunityJoinButton from "../../shared/components/CommunityJoinButton";
import Loading from "../../shared/components/Loading";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";
import PageHeader from "../../shared/ui/PageHeader";
import ConnectionNotice from "../../shared/ui/ConnectionNotice";
import Avatar from "../../shared/ui/Avatar";
import { VerifiedBadge } from "../../shared/ui/VerifiedBadge";
import { useSearchSection } from "../../features/search/hooks/useSearchSection";
import { getCommunityEventsRequest } from "../../features/events/services/events.service";
import CommunityHighlights from "./CommunityHighlights";
import CommunityFeed from "./CommunityFeed";
import CommunityCaptains from "./CommunityCaptains";
import CommunityLocation from "./CommunityLocation";
import { useCommunityDetail } from "../../features/communities/hooks/useCommunityDetail";
import { communityPath } from "../../features/communities/utils/communityPath";
import { isStaff } from "../../features/communities/utils/communityErrors";
import CommunityRequestButton from "../../shared/components/CommunityRequestButton";
import ReportMenu from "../../features/reports/components/ReportMenu";
import { useAuth } from "../../features/auth/hooks/useAuth";
import useBack from "../../shared/hooks/useBack";

function CommunityProfile() {
  const { slug } = useParams();
  const navigate = useNavigate();
  const goBack = useBack("/communities");
  const { currentUser } = useAuth();
  const { t } = useTranslation();
  const { community, setCommunity, loading, error, offline, refetch } = useCommunityDetail(slug);
  // Shared by the "Próximas" counter, «Próxima quedada» and the list, so it is requested once
  const eventsSection = useSearchSection(
    (page) => getCommunityEventsRequest(community.slug || community.name, { page, size: 10 }),
    `community-events:${community?.id}`,
    Boolean(community),
  );

  // Owner and moderators manage the community (T19b); a member still in its archived chat reads it from there (T65c)
  const canManage = community && currentUser && isStaff(community.role);
  const hasSettings = canManage || Boolean(community?.role && community.archivedChat);

  useEffect(() => {
    if (!slug) {
      navigate("/communities");
    }
  }, [slug, navigate]);

  // Links shared before T14 carry the name: move to the canonical URL with the slug
  useEffect(() => {
    if (community?.slug && community.slug !== slug) {
      navigate(communityPath(community), { replace: true });
    }
  }, [community, slug, navigate]);

  const handleToggleCommunity = (newRole) => {
    setCommunity((prev) => {
      const wasJoined = !!prev.role;
      const isJoining = !!newRole;
      const delta = isJoining && !wasJoined ? 1 : !isJoining && wasJoined ? -1 : 0;
      return { ...prev, role: newRole, memberCount: prev.memberCount + delta };
    });
  };

  if (loading) {
    return (
      <div className="community-profile-page">
        <Loading />
      </div>
    );
  }

  if (error || !community) {
    return (
      <div className="community-profile-page">
        <PageHeader title={t("community.title")} onBack={goBack} />
        {offline
          ? <ConnectionNotice title={t("offline.community")} onRetry={refetch} />
          : <FormError message={error || t("community.notFound")} />}
      </div>
    );
  }

  const eventsCount = eventsSection.loading || eventsSection.error
    ? "–"
    : `${eventsSection.items.length}${eventsSection.hasMore ? "+" : ""}`;

  return (
    <div className="profile-page community-profile-page">
      <PageHeader
        title={community.name}
        onBack={goBack}
        actions={(
          <>
            {hasSettings && (
              <button type="button" onClick={() => navigate(communityPath(community, "/settings"))} aria-label={t("community.settingsLabel")} title={t("community.settings")}>
                <FiSettings aria-hidden="true" />
              </button>
            )}
            {community.role !== "OWNER" && (
              <ReportMenu
                menuTitle={community.name}
                actionLabel={t("community.report")}
                targetType="COMMUNITY"
                target={community.slug || community.name}
              />
            )}
          </>
        )}
      />

      <section className="pf-top" aria-label={t("community.data")}>
        <Avatar src={community.imageUrl} name={community.name} size="xl" />
        <div className="pf-stats">
          {/* T65b (D-053.5): the members open from here, on their own screen */}
          <button type="button" className="pf-stat" onClick={() => navigate(communityPath(community, "/members"))} aria-label={t("community.seeMembers")}>
            <span className="pf-stat__count">{community.memberCount || 0}</span>
            <span className="pf-stat__label">{t("community.membersTitle")}</span>
          </button>
          <div className="pf-stat">
            <span className="pf-stat__count">{eventsCount}</span>
            {/* T114 (C-2): it counts the upcoming ones only, so the past ones below do not contradict it */}
            <span className="pf-stat__label">{t("community.upcoming")}</span>
          </div>
        </div>
      </section>

      <div className="pf-info">
        <p className="pf-name">
          {community.name}
          {community.verified && <VerifiedBadge />}
          {community.role === "OWNER" && <span className="pf-role-label">{t("community.youCaptain")}</span>}
        </p>
        {community.description && <p className="pf-bio">{community.description}</p>}
        <CommunityLocation community={community} />
        {community.visibility === "PRIVATE" && <p className="pf-meta">{t("community.private")}</p>}
      </div>

      <CommunityCaptains community={community} />

      <div className="pf-actions">
        {community.visibility === "PRIVATE" && !community.role ? (
          <CommunityRequestButton
            communityId={community.id}
            joinRequested={community.joinRequested}
            onRequested={() => setCommunity((prev) => ({ ...prev, joinRequested: true }))}
          />
        ) : community.role === "OWNER" ? null : (
          <CommunityJoinButton
            communityId={community.id}
            role={community.role}
            joinLabel={t("home.join")}
            memberLabel={t("home.member")}
            onToggle={handleToggleCommunity}
          />
        )}
        {/* T114 (C-4): what a captain does most, with the community already chosen in the form */}
        {canManage && (
          <Button variant="secondary" onClick={() => navigate(`/events/new?community=${encodeURIComponent(community.id)}`)}>
            {t("eventEditor.create")}
          </Button>
        )}
      </div>

      <CommunityHighlights community={community} eventsSection={eventsSection} />

      <CommunityFeed community={community} eventsSection={eventsSection} />
    </div>
  );
}

export default CommunityProfile;
