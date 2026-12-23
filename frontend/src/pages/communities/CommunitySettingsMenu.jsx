import "./CommunitySettingsMenu.css";
import { SettingsAction, SettingsGroup, SettingsLink } from "../../shared/ui/SettingsRows";
import { useParams, useNavigate } from "react-router-dom";
import { useCommunityDetail } from "../../features/communities/hooks/useCommunityDetail";
import { communityPath } from "../../features/communities/utils/communityPath";
import { deleteCommunityRequest, getCommunityChatRequest } from "../../features/communities/services/communities.service";
import { useEffect, useState } from "react";
import ConfirmSheet from "../../shared/ui/ConfirmSheet";
import FormError from "../../shared/forms/FormError";
import { isStaff } from "../../features/communities/utils/communityErrors";
import Loading from "../../shared/components/Loading";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useVerificationRequest, verificationState } from "../../features/communities/hooks/useVerificationRequest";
import { useTranslation } from "react-i18next";

// communitySettings.verification.<state>


export default function CommunitySettingsMenu() {
  const { t } = useTranslation();
  const { slug } = useParams();
  const navigate = useNavigate();
  const { community, loading } = useCommunityDetail(slug);
  const { currentUser } = useAuth();
  const [error, setError] = useState("");
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const isOwner = community?.role === 'OWNER';
  const { request: verification, loading: verificationLoading } = useVerificationRequest(slug, isOwner);
  const verificationDetail = verificationLoading ? "" : t(`communitySettings.verificationState.${verificationState(community?.verified, verification)}`);
  const staff = isStaff(community?.role);
  const archivedChat = useArchivedChat(community);

  // Owner and moderators manage the community (T19b); a member still in its archived chat reads it from here (T65c);
  // anyone else goes back to its page
  useEffect(() => {
    if (!loading && community && currentUser && !staff && !(community.role && community.archivedChat)) {
      navigate(communityPath(community));
    }
  }, [loading, community, currentUser, staff, navigate]);

  const handleDeleteCommunity = async () => {
    setDeleting(true);
    setError("");
    try {
      if (community?.id) {
        await deleteCommunityRequest(community.id);
        navigate("/communities");
      }
    } catch (err) {
      console.error("Error al borrar la comunidad:", err);
      setError(t("communitySettings.deleteError", { message: err.message }));
    } finally {
      setDeleting(false);
    }
  };

  const to = (section) => communityPath(community, `/settings/${section}`);

  if (loading || !community) return <Loading />;

  const chatGroup = archivedChat && (
    <SettingsGroup title={t("events.chat")}>
      <SettingsLink label={t("communitySettings.archivedChat")} to="/messages" state={archivedChat} />
    </SettingsGroup>
  );

  if (!staff) return <div className="community-settings-menu">{chatGroup}</div>;

  return (
    <div className="community-settings-menu">
      <SettingsGroup title={t("communitySettings.info")}>
        <SettingsLink label={t("communitySettings.edit")} to={to("edit")} />
        {isOwner && <SettingsLink label={t("communitySettings.verification")} detail={verificationDetail} to={to("verification")} />}
        {/* T76 (D-061.5): how the direction designates the captains of a verified community (Yago, PR 510: here, not on its page) */}
        {community.verified && <SettingsLink label={t("communitySettings.coordinators")} to="/legal/coordinadoras" />}
        {/* T69c-2: weekly counts for the captains of a verified community (in its settings, not on its page) */}
        {community.verified && <SettingsLink label={t("communitySettings.figures")} to={to("figures")} />}
      </SettingsGroup>
      <SettingsGroup title={t("communitySettings.management")}>
        <SettingsLink label={t("community.membersTitle")} to={to("members")} />
        {community.visibility === "PRIVATE" && <SettingsLink label={t("communitySettings.requests")} to={to("requests")} />}
        <SettingsLink label={t("communitySettings.banned")} to={to("banned")} />
        <SettingsLink label={t("communitySettings.log")} to={to("log")} />
      </SettingsGroup>
      {chatGroup}
      {isOwner && (
        <SettingsAction
          label={t("communitySettings.delete")}
          description={t("communitySettings.deleteHint")}
          danger
          onClick={() => setConfirmingDelete(true)}
        />
      )}
      <FormError message={confirmingDelete ? "" : error} />
      <ConfirmSheet
        open={confirmingDelete}
        title={t("communitySettings.delete")}
        message={t("communitySettings.deleteText")}
        confirmLabel={t("events.photos.deleteConfirm")}
        destructive
        loading={deleting}
        error={error}
        onConfirm={handleDeleteCommunity}
        onCancel={() => { if (!deleting) { setConfirmingDelete(false); setError(""); } }}
      />
    </div>
  );
}

/**
 * T65c (D-052.6): the archived chat of the community, read only, for whoever is still in it. Null until known (or
 * if it cannot be opened); then the navigation state that opens it in Messages without adding it to the chat list.
 */
function useArchivedChat(community) {
  // The chat found for which community: a stale answer for another one is never shown
  const [found, setFound] = useState(null);
  const id = community?.id;
  const enabled = Boolean(community?.role && community.archivedChat);
  useEffect(() => {
    if (!enabled || !id) return undefined;
    let cancelled = false;
    getCommunityChatRequest(id)
      .then((result) => {
        if (!cancelled && result?.conversationId) setFound({ communityId: id, conversationId: result.conversationId });
      })
      .catch(() => {});
    return () => { cancelled = true; };
  }, [enabled, id]);
  if (!enabled || !found || found.communityId !== id) return null;
  return {
    selectedConversation: {
      conversationId: found.conversationId,
      type: "GROUP",
      displayName: community.name,
      displayImage: community.imageUrl || null,
      archived: true,
    },
  };
}
