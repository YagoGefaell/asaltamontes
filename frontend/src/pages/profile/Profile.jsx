import "./Profile.css";
import { useState, useEffect } from "react";
import { FaLock } from "react-icons/fa";
import { VerifiedBadge } from "../../shared/ui/VerifiedBadge";
import { FiSettings } from "react-icons/fi";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import ProfileFollowButton from "../../features/users/components/ProfileFollowButton";
import ShareProfileButton from "../../features/users/components/ShareProfileButton";
import Button from "../../shared/forms/Button";
import Loading from "../../shared/components/Loading";
import Avatar from "../../shared/ui/Avatar";
import PageHeader from "../../shared/ui/PageHeader";
import { OverflowMenu, PopoverMenuItem } from "../../shared/ui/PopoverMenu";
import { ProfileEventsSection, ProfileCommunitiesSection, ProfilePostsSection, ProfileSectionsGroup } from "./ProfileSections";
import FormError from "../../shared/forms/FormError";
import { reportPath } from "../../features/reports/utils/reportPath";
import { blockUserRequest, unblockUserRequest } from "../../features/users/services/users.service";
import { getPrivateConversationRequest } from "../../features/messages/services/messages.service";
import { useChatMute } from "../../features/messages/hooks/useChatMute";
import ProfileFirstSteps from "../../features/users/components/ProfileFirstSteps";
import useScrollRestore from "../../shared/hooks/useScrollRestore";
import { useTranslation } from "react-i18next";

function Profile({ 
  userData = null, 
  isOwnProfile = true, 
  loading = false, 
  error = null, 
  onBack = null
}) {
  const { t } = useTranslation();
  const { currentUser, setCurrentUser } = useAuth();
  const { userProfile, loading: contextLoading } = useUserProfile();
  const navigate = useNavigate();
  const [openChatLoading, setOpenChatLoading] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  const [blockError, setBlockError] = useState("");
  const [shareError, setShareError] = useState("");
  // Local override after (un)blocking; null = what the server said
  const [blockedOverride, setBlockedOverride] = useState(null);
  // T55c (D-049): the private chat with her, to mute it from the «…» (only when there is one)
  const [privateChat, setPrivateChat] = useState(null);
  const { mute, unmute, error: muteError } = useChatMute();
  // T97b: coming back from a «Ver todas», a quedada or a post, at the same height
  useScrollRestore();

  // Use props data if provided, otherwise use context data
  const profileData = userData || userProfile;
  const isLoading = loading || contextLoading;

  // Initialize currentUser in AuthContext when own profile loads
  useEffect(() => {
    if (isOwnProfile && profileData && !currentUser) {
      setCurrentUser({
        username: profileData.username,
        followersCount: profileData.followersCount || 0,
        followingCount: profileData.followingCount || 0,
      });
    }
  }, [isOwnProfile, profileData, currentUser, setCurrentUser]);

  const handleOpenChat = async () => {
    if (!profileData?.username) return;

    setOpenChatLoading(true);

    try {
      navigate("/messages", {
        state: {
          selectedConversation: {
            username: profileData.username,
            fullName: profileData.fullName?.trim() || null,
            avatarUrl: profileData.profilePictureUrl || null,
          },
        },
      });
    } finally {
      setOpenChatLoading(false);
    }
  };
  
  // Reversible: no confirmation. A failure is shown inside the sheet, which stays open to retry
  const handleToggleBlock = async (isBlocked) => {
    const username = profileData?.username;
    if (!username) return;
    setBlockError("");
    try {
      if (isBlocked) {
        await unblockUserRequest(username);
      } else {
        await blockUserRequest(username);
      }
      setBlockedOverride(!isBlocked);
      setMenuOpen(false);
    } catch (err) {
      setBlockError(err.message);
    }
  };

  const otherUsername = isOwnProfile ? null : profileData?.username;
  useEffect(() => {
    if (!menuOpen || !otherUsername) return undefined;
    let cancelled = false;
    getPrivateConversationRequest(otherUsername)
      .then((chat) => { if (!cancelled) setPrivateChat(chat); })
      .catch(() => { if (!cancelled) setPrivateChat(null); });
    return () => { cancelled = true; };
  }, [menuOpen, otherUsername]);

  const chatMuted = Boolean(privateChat?.mute?.muted);
  const handleToggleMute = async () => {
    const id = privateChat?.conversationId;
    if (!id) return;
    const state = chatMuted ? await unmute(id) : await mute(id);
    if (state) setPrivateChat((chat) => ({ ...chat, mute: state }));
  };

  if (isLoading) return <Loading />;

  if (error) {
    return (
      <div className="profile-page">
        <PageHeader title={t("nav.profile")} onBack={onBack} />
        <div className="pf-error">
          <p>{error}</p>
          <Button onClick={() => navigate("/search")}>{t("profile.backToSearch")}</Button>
        </div>
      </div>
    );
  }

  if (!profileData) {
    return isOwnProfile ? (
      <p className="no-profile">No hay perfil disponible.</p>
    ) : null;
  }

  const {
    username = "usuario",
    fullName = "",
    bio = "",
    profilePictureUrl,
    verified = false,
    followersCount = 0,
    followingCount = 0,
  } = profileData;

  const displayFollowersCount = isOwnProfile && currentUser
    ? currentUser.followersCount
    : (followersCount || 0);

  const displayFollowingCount = isOwnProfile && currentUser
    ? currentUser.followingCount
    : (followingCount || 0);

  const isBlockedByMe = blockedOverride ?? Boolean(profileData.isBlockedByMe);
  // Private profile she is not approved for: header only, no lists, events or communities (D-025)
  const isLocked = !isOwnProfile && profileData.canViewContent === false;
  const isPrivate = profileData.isPublicProfile === false;
  const base = isOwnProfile ? "/me" : `/users/${username}`;

  return (
    <div className="profile-page">
      <PageHeader
        title={username}
        onBack={isOwnProfile ? undefined : onBack}
        actions={
          isOwnProfile ? (
            <button type="button" onClick={() => navigate("/settings")} aria-label={t("profile.settings")}>
              <FiSettings aria-hidden="true" />
            </button>
          ) : (
            <OverflowMenu
              menuLabel={t("profile.options", { username })}
              open={menuOpen}
              onOpenChange={(value) => { setMenuOpen(value); if (!value) setBlockError(""); }}
              closeOnSelect={false}
            >
              <FormError message={blockError || muteError} />
              {privateChat?.conversationId && (
                <PopoverMenuItem onClick={handleToggleMute}>
                  {chatMuted ? t("profile.unmuteChat") : t("profile.muteChat")}
                </PopoverMenuItem>
              )}
              <PopoverMenuItem danger onClick={() => handleToggleBlock(isBlockedByMe)}>
                {isBlockedByMe ? t("profile.unblock") : t("profile.block")}
              </PopoverMenuItem>
              <PopoverMenuItem danger onClick={() => navigate(reportPath("USER", username))}>
                {t("profile.report")}
              </PopoverMenuItem>
            </OverflowMenu>
          )
        }
      />

      <section className="pf-top" aria-label={t("profile.data")}>
        <Avatar src={profilePictureUrl} name={fullName || username} size="xl" />
        <div className="pf-stats">
          <button type="button" className="pf-stat" onClick={() => navigate(`${base}/followers`)} aria-label={t("profile.seeFollowers")} disabled={isLocked}>
            <span className="pf-stat__count">{displayFollowersCount}</span>
            <span className="pf-stat__label">{t("profile.followers")}</span>
          </button>
          <button type="button" className="pf-stat" onClick={() => navigate(`${base}/following`)} aria-label={t("profile.seeFollowing")} disabled={isLocked}>
            <span className="pf-stat__count">{displayFollowingCount}</span>
            <span className="pf-stat__label">{t("profile.following")}</span>
          </button>
        </div>
      </section>

      <div className="pf-info">
        <p className="pf-name">
          {fullName || username}
          {isPrivate && <FaLock className="pf-lock" aria-label={t("profile.private")} />}
          {verified && <VerifiedBadge label={t("posts.verified")} />}
        </p>
        {bio && <p className="pf-bio">{bio}</p>}
      </div>

      {!isOwnProfile && isBlockedByMe && (
        <p className="pf-blocked">{t("profile.blocked")}</p>
      )}

      <div className="pf-actions">
        {isOwnProfile ? (
          // T116 (Yago, PR 532): two equal buttons, like Seguir · Mensaje on someone else's profile
          <>
            <Button variant="secondary" onClick={() => navigate("/settings/profile")}>{t("profile.edit")}</Button>
            <ShareProfileButton username={username} onError={setShareError} />
          </>
        ) : (
          !isBlockedByMe && (
            <>
              <ProfileFollowButton
                username={profileData.username}
                isFollowing={profileData.isFollowing || false}
                isFollowRequested={profileData.isFollowRequested || false}
                isPrivate={isPrivate}
              />
              <Button
                variant="secondary"
                onClick={handleOpenChat}
                loading={openChatLoading}
                disabled={openChatLoading}
              >
                {t("profile.message")}
              </Button>
            </>
          )
        )}
      </div>

      {isOwnProfile && <FormError message={shareError} />}

      {isOwnProfile && <ProfileFirstSteps />}

      {isLocked && !isBlockedByMe && (
        <div className="pf-locked">
          <FaLock aria-hidden="true" />
          <p className="pf-locked__title">{t("profile.lockedTitle")}</p>
          <p className="pf-locked__text">{t("profile.lockedText")}</p>
        </div>
      )}

      {(isOwnProfile || !isBlockedByMe) && !isLocked && (
        // D-079 (T97): sections one under the other, no tabs: Quedadas · Comunidades · (Logros, Q3) · Publicaciones
        <ProfileSectionsGroup enabled={isOwnProfile}>
          <ProfileEventsSection
            username={username}
            isOwn={isOwnProfile}
            attendedCount={profileData.attendedCount}
            canViewAttended={isOwnProfile || Boolean(profileData.canViewAttended)}
          />
          <ProfileCommunitiesSection username={username} isOwn={isOwnProfile} />
          <ProfilePostsSection username={username} isOwn={isOwnProfile} />
        </ProfileSectionsGroup>
      )}
    </div>
  );
}

export default Profile;
