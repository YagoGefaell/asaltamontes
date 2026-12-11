// UserCard.jsx
import React, { useState } from "react";
import { useNavigate } from "react-router-dom";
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
  const [pressed, setPressed] = useState(false);
  const navigate = useNavigate();
  const avatarUrl = formatters.avatar(profilePictureUrl, fullName, username);

  const handleCardClick = (e) => {
    const target = e.target;
    if (target.closest('button') || target.closest('.user-card-action')) {
      return;
    }
    
    navigate(`/users/${username}`);
  };

  const handlePressStart = (e) => {
    if (e.target.closest('button') || e.target.closest('.user-card-action')) {
      return;
    }
    setPressed(true);
  };

  const handlePressEnd = () => {
    setPressed(false);
  };

  const handleChatClick = (e) => {
    e.stopPropagation();
    if (onChatClick && !chatLoading) {
      onChatClick(username);
    }
  };

  return (
    <div
      className={`user-card ${pressed ? "pressed" : ""}`}
      onClick={handleCardClick}
      onMouseDown={handlePressStart}
      onMouseUp={handlePressEnd}
      onMouseLeave={handlePressEnd}
    >
      <Avatar src={avatarUrl} name={fullName || username} className="user-avatar" />
      <div className="user-info">
        <UserName name={fullName || username} verified={verified} className="user-name" />
        <span className="user-username">@{username}</span>
      </div>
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
            {chatLoading ? "..." : "Abrir chat"}
          </Button>
        </div>
      )}
    </div>
  );
};

export default UserCard;
