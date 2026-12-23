import "./Notifications.css";
import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { FiBell, FiCalendar } from "react-icons/fi";
import { useNotifications } from "../../features/notifications/hooks/useNotifications";
import {
  formatAge,
  notificationDestination,
  notificationText,
} from "../../features/notifications/utils/notificationText";
import FollowRequestsRow from "../../features/users/components/FollowRequestsRow";
import { useFollowRequestsSummary } from "../../features/users/hooks/useFollowRequestsSummary";
import FollowUserButton from "../../shared/components/FollowUserButton";
import Avatar from "../../shared/ui/Avatar";
import EmptyState from "../../shared/ui/EmptyState";
import RowsSkeleton from "../../shared/ui/RowsSkeleton";
import { groupByFreshness, isRecentForFollowBack } from "../../features/notifications/utils/notificationSections";
import PageHeader from "../../shared/ui/PageHeader";
import LoadMore from "../../shared/ui/LoadMore";
import useBack from "../../shared/hooks/useBack";

const Notifications = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const goBack = useBack("/home");
  const { items: all, unreadCount, hasMore, loading, error, loadMore, refresh, markRead, markAllRead } = useNotifications();
  // The requests live in their own row and screen (T40b); here only the rest
  const items = all.filter((n) => n.type !== "FOLLOW_REQUEST");
  const requests = useFollowRequestsSummary();

  // Everything is marked as read on entering (the Home counter clears), but what was new stays highlighted for the visit
  const [fresh, setFresh] = useState(() => new Set());
  const unseen = items.filter((n) => !n.readAt && !fresh.has(n.id)).map((n) => n.id);
  if (unseen.length > 0) setFresh(new Set([...fresh, ...unseen]));
  const hasUnread = unreadCount > 0 || all.some((n) => !n.readAt);
  // Once per set of unread ones: if marking fails, the refresh brings the same ones back and must not ask again (BUG-207)
  const unreadKey = hasUnread ? `${unreadCount}:${all.filter((n) => !n.readAt).map((n) => n.id).join(",")}` : null;
  const markedKey = useRef(null);
  useEffect(() => {
    if (!unreadKey || markedKey.current === unreadKey) return;
    markedKey.current = unreadKey;
    markAllRead();
  }, [unreadKey, markAllRead]);

  const isNew = (notification) => fresh.has(notification.id) || !notification.readAt;

  const open = (notification) => {
    markRead(notification);
    const destination = notificationDestination(notification);
    if (destination) navigate(destination.to, destination.state ? { state: destination.state } : undefined);
  };

  return (
    <div className="notifications-page">
      <PageHeader
        title={t("notifications.title")}
        onBack={goBack}
      />

      {error && (
        <div className="notif-error" role="alert">
          <p>{error}</p>
          <button type="button" onClick={refresh}>{t("common.retry")}</button>
        </div>
      )}

      <FollowRequestsRow total={requests.total} latest={requests.latest} />

      {!error && loading && all.length === 0 && <RowsSkeleton count={5} avatar={32} label={t("notifications.loading")} />}

      {!error && !loading && items.length === 0 && requests.total === 0 && (
        <EmptyState title={t("notifications.empty")} description={t("notifications.emptyHint")} />
      )}

      {groupByFreshness(items, isNew).map((section) => (
        <section
          key={section.key}
          className="notif-section"
          aria-labelledby={section.label ? `notif-section-${section.key}` : undefined}
        >
          {section.label && <h2 id={`notif-section-${section.key}`} className="notif-section__title">{section.label}</h2>}
          <ul className="notifications-list">
            {section.items.map((notification) => {
              const { text, detail } = notificationText(notification);
              const unread = isNew(notification);
              const actor = notification.actor;
              // T40c: a group shows its two latest people overlapped
              const group = (notification.actorCount || 1) > 1;
              const stack = group ? (notification.recentActors || []).slice(0, 2) : [];
              return (
                <li key={notification.id} className={`notification-item${unread ? " unread" : ""}`}>
                  <button type="button" className="notif-main" onClick={() => open(notification)}>
                    {stack.length > 1 ? (
                      <span className="notif-stack" aria-hidden="true">
                        {stack.map((person) => (
                          <Avatar key={person.username} src={person.profilePictureUrl} name={person.fullName || person.username} size="sm" className="notif-stack__avatar" />
                        ))}
                      </span>
                    ) : actor ? (
                      <Avatar src={actor.profilePictureUrl} name={actor.fullName || actor.username} size="sm" />
                    ) : (
                      // T117: with no person behind it, a grey icon the size of an avatar (calendar for quedadas)
                      <span className="notif-icon" aria-hidden="true">
                        {notification.target?.type === "EVENT" ? <FiCalendar /> : <FiBell />}
                      </span>
                    )}
                    <span className="notif-content">
                      <span className="notif-text">{text}</span>
                      {detail && <span className="notif-detail">{detail}</span>}
                      <span className="notif-time">{formatAge(notification.createdAt)}</span>
                    </span>
                    {unread && <span className="notif-dot" aria-label={t("notifications.new")} />}
                  </button>
                  {notification.type === "NEW_FOLLOWER" && actor && !group && isRecentForFollowBack(notification.createdAt) && (
                    <div className="notif-action">
                      <FollowUserButton
                        userId={actor.username}
                        initialIsFollowing={Boolean(actor.followedByMe)}
                        initialIsRequested={Boolean(actor.followRequestedByMe)}
                        isPrivate={Boolean(actor.privateProfile)}
                        followLabel={t("notifications.followBack")}
                      />
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
        </section>
      ))}

      <LoadMore hasMore={hasMore} loading={loading} onLoadMore={loadMore} className="notif-more" />
    </div>
  );
};

export default Notifications;
