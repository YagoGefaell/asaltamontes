import "./Profile.css";
import { useState, useEffect } from "react";
import { FaCheckCircle, FaLock } from "react-icons/fa";
import { FiMenu } from "react-icons/fi";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useUserProfile } from "../../features/users/hooks/useUserProfile";
import ProfileFollowButton from "../../features/users/components/ProfileFollowButton";
import Button from "../../shared/forms/Button";
import Loading from "../../shared/components/Loading";
import Avatar from "../../shared/ui/Avatar";
import PageHeader from "../../shared/ui/PageHeader";
import Tabs from "../../shared/ui/Tabs";
import { OverflowMenu, PopoverMenuItem } from "../../shared/ui/PopoverMenu";
import { ProfilePosts, ProfileEvents, ProfileCommunities } from "./ProfileTabs";
import FormError from "../../shared/forms/FormError";
import { reportPath } from "../../features/reports/utils/reportPath";
import { blockUserRequest, unblockUserRequest } from "../../features/users/services/users.service";
import { getPrivateConversationRequest } from "../../features/messages/services/messages.service";
import { useChatMute } from "../../features/messages/hooks/useChatMute";
import ProfileFirstSteps from "../../features/users/components/ProfileFirstSteps";

function Profile({ 
  userData = null, 
  isOwnProfile = true, 
  loading = false, 
  error = null, 
  onBack = null
}) {
  const { currentUser, setCurrentUser } = useAuth();
  const { userProfile, loading: contextLoading } = useUserProfile();
  const navigate = useNavigate();
  const [openChatLoading, setOpenChatLoading] = useState(false);
  const [tab, setTab] = useState("posts");
  const [menuOpen, setMenuOpen] = useState(false);
  const [blockError, setBlockError] = useState("");
  // Local override after (un)blocking; null = what the server said
  const [blockedOverride, setBlockedOverride] = useState(null);
  // T55c (D-049): the private chat with her, to mute it from the «…» (only when there is one)
  const [privateChat, setPrivateChat] = useState(null);
  const { mute, unmute, error: muteError } = useChatMute();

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
        <PageHeader title="Perfil" onBack={onBack} />
        <div className="pf-error">
          <p>{error}</p>
          <Button onClick={() => navigate("/search")}>Volver a la búsqueda</Button>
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
    isVerified = false,
    followersCount = 0,
    followingCount = 0,
    attendedCount = 0,
  } = profileData;

  // D-072: her followers and following are hers alone; the others only get how many events she went to
  const displayFollowersCount = currentUser?.followersCount ?? followersCount;
  const displayFollowingCount = currentUser?.followingCount ?? followingCount;
  // Which ones: herself and her friends (canViewAttended)
  const canOpenAttended = isOwnProfile || profileData.canViewAttended === true;

  const isBlockedByMe = blockedOverride ?? Boolean(profileData.isBlockedByMe);
  // Private profile she is not approved for: header only, no lists, events or communities (D-025)
  const isLocked = !isOwnProfile && profileData.canViewContent === false;
  const isPrivate = profileData.isPublicProfile === false;
  const base = isOwnProfile ? "/me" : `/users/${username}`;
  const tabs = [
    { id: "posts", label: "Publicaciones" },
    { id: "events", label: "Quedadas" },
    { id: "communities", label: "Comunidades" },
  ];

  return (
    <div className="profile-page">
      <PageHeader
        title={username}
        onBack={isOwnProfile ? undefined : onBack}
        actions={
          isOwnProfile ? (
            <button type="button" onClick={() => navigate("/settings")} aria-label="Ir a ajustes">
              <FiMenu aria-hidden="true" />
            </button>
          ) : (
            <OverflowMenu
              menuLabel={`Opciones de @${username}`}
              open={menuOpen}
              onOpenChange={(value) => { setMenuOpen(value); if (!value) setBlockError(""); }}
              closeOnSelect={false}
            >
              <FormError message={blockError || muteError} />
              {privateChat?.conversationId && (
                <PopoverMenuItem onClick={handleToggleMute}>
                  {chatMuted ? "Dejar de silenciar el chat" : "Silenciar el chat"}
                </PopoverMenuItem>
              )}
              <PopoverMenuItem danger onClick={() => handleToggleBlock(isBlockedByMe)}>
                {isBlockedByMe ? "Desbloquear" : "Bloquear"}
              </PopoverMenuItem>
              <PopoverMenuItem danger onClick={() => navigate(reportPath("USER", username))}>
                Denunciar
              </PopoverMenuItem>
            </OverflowMenu>
          )
        }
      />

      <section className="pf-top" aria-label="Datos del perfil">
        <Avatar src={profilePictureUrl} name={fullName || username} size="xl" />
        <div className="pf-stats">
          {canOpenAttended ? (
            <button type="button" className="pf-stat" onClick={() => navigate(`${base}/attended`)} aria-label={`Ver las ${attendedCount} quedadas a las que ${isOwnProfile ? "has" : "ha"} ido`}>
              <span className="pf-stat__count">{attendedCount}</span>
              <span className="pf-stat__label">Quedadas</span>
            </button>
          ) : (
            <div className="pf-stat pf-stat--static">
              <span className="pf-stat__count">{attendedCount}</span>
              <span className="pf-stat__label">Quedadas</span>
            </div>
          )}
          {isOwnProfile && (
            <>
              <button type="button" className="pf-stat" onClick={() => navigate("/me/followers")} aria-label="Ver seguidoras">
                <span className="pf-stat__count">{displayFollowersCount}</span>
                <span className="pf-stat__label">Seguidoras</span>
              </button>
              <button type="button" className="pf-stat" onClick={() => navigate("/me/following")} aria-label="Ver a quién sigues">
                <span className="pf-stat__count">{displayFollowingCount}</span>
                <span className="pf-stat__label">Siguiendo</span>
              </button>
            </>
          )}
        </div>
      </section>

      <div className="pf-info">
        <p className="pf-name">
          {fullName || username}
          {isPrivate && <FaLock className="pf-lock" aria-label="Perfil privado" />}
          {isVerified && <FaCheckCircle className="pf-verified" aria-label="Cuenta verificada" />}
        </p>
        {bio && <p className="pf-bio">{bio}</p>}
      </div>

      {!isOwnProfile && isBlockedByMe && (
        <p className="pf-blocked">Has bloqueado a esta usuaria.</p>
      )}

      <div className="pf-actions">
        {isOwnProfile ? (
          <Button variant="secondary" onClick={() => navigate("/settings/profile")}>Editar perfil</Button>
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
                Mensaje
              </Button>
            </>
          )
        )}
      </div>

      {isOwnProfile && <ProfileFirstSteps />}

      {isLocked && !isBlockedByMe && (
        <div className="pf-locked">
          <FaLock aria-hidden="true" />
          <p className="pf-locked__title">Este perfil es privado</p>
          <p className="pf-locked__text">Pide seguir a esta usuaria y, cuando te acepte, verás sus quedadas y comunidades.</p>
        </div>
      )}

      {(isOwnProfile || !isBlockedByMe) && !isLocked && (
        <>
          <Tabs tabs={tabs} value={tab} onChange={setTab} label="Contenido del perfil" idPrefix="profile" className="pf-tabs" />
          {tab === "posts" && <ProfilePosts username={username} isOwn={isOwnProfile} />}
          {tab === "events" && <ProfileEvents username={isOwnProfile ? null : username} />}
          {tab === "communities" && <ProfileCommunities username={isOwnProfile ? null : username} />}
        </>
      )}
    </div>
  );
}

export default Profile;
