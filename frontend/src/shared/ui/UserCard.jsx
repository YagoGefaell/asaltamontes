import { useTranslation } from "react-i18next";
// UserCard.jsx
import React from "react";
import { Link } from "react-router-dom";
import FollowUserButton from "../components/FollowUserButton";
import Button from "../forms/Button";
import Avatar from "./Avatar";
import { UserName } from "./VerifiedBadge";
import { formatters } from "../../utils/helpers";
import "./UserCard.css";

const UserCard = ({ 
  fullName, 
  username, 
  profilePictureUrl, 
  verified = false,
  showFollowButton = false,
  isFollowing = false,
  isFollowRequested = false,
  isPrivate = false,
  onFollowToggle = null,
  showChatButton = false,
  onChatClick = null,
  chatLoading = false
}) => {
  const { t } = useTranslation();
  const avatarUrl = formatters.avatar(profilePictureUrl, fullName, username);

  const handleChatClick = (e) => {
    e.stopPropagation();
    if (onChatClick && !chatLoading) {
      onChatClick(username);
    }
  };

  return (
    // BUG-171: the profile is a real link (keyboard and screen reader); its ::after stretches it over the whole
    // row, and the follow/chat action sits above it, so the row keeps opening the profile when tapped anywhere
    <div className="user-card">
      <Link to={`/users/${encodeURIComponent(username)}`} className="user-card__link">
        <span className="user-card__avatar" aria-hidden="true">
          <Avatar src={avatarUrl} name={fullName || username} className="user-avatar" />
        </span>
        <span className="user-info">
          <UserName name={fullName || username} verified={verified} className="user-name" />
          <span className="user-username">@{username}</span>
        </span>
      </Link>
      {showFollowButton && (
        <div className="user-card-action">
          <FollowUserButton
            userId={username}
            initialIsFollowing={isFollowing}
            initialIsRequested={isFollowRequested}
            isPrivate={isPrivate}
            onToggle={onFollowToggle}
          />
        </div>
      )}
      {!showFollowButton && showChatButton && (
        <div className="user-card-action">
          <Button
            variant="primary"
            size="small"
            onClick={handleChatClick}
            disabled={chatLoading}
          >
            {chatLoading ? "..." : t("search.openChat")}
          </Button>
        </div>
      )}
    </div>
  );
};

export default UserCard;
